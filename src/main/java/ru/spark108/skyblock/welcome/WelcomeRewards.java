package ru.spark108.skyblock.welcome;

import net.minecraft.resources.ResourceLocation;
import ru.spark108.skyblock.protection.WelcomePayout;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/** Ordered, server-wide reservations. Neither the screen nor a player save owns the claim state. */
public final class WelcomeRewards {
    public static final int MAX_SLOTS = 128;
    public enum Status { AVAILABLE, RESERVED, GRANTED, CLOSED, PENDING, REVIEW, DISABLED }
    public enum Result { NONE, SUCCESS, NOT_ELIGIBLE, NO_ISLAND, ALREADY_CLAIMED, FULL, UNAVAILABLE, INVALID, REVIEW, STORAGE }

    public record Slot(String item, int count, String currency, double amount) {
        public Slot {
            item = item == null ? "" : item.strip();
            currency = currency == null ? "" : currency.strip();
            if (item.isEmpty()) {
                if (currency.isEmpty() || currency.length() > 128 || count != 0 || !Double.isFinite(amount) || amount <= 0)
                    throw new IllegalArgumentException("Invalid reward currency or amount");
            } else if (item.length() > 256 || ResourceLocation.tryParse(item) == null || count <= 0
                    || !currency.isEmpty() || amount != 0) {
                throw new IllegalArgumentException("Invalid reward item or count");
            }
        }

        public boolean isCurrency() { return !currency.isEmpty(); }
        public String amountText() { return BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString(); }
    }

    public record Preview(int place, int remaining, int limit, Status status, List<Slot> slots) {
        public static final Preview DISABLED = new Preview(0, 0, 0, Status.DISABLED, List.of());
        public Preview { slots = List.copyOf(slots); }
    }

    /** Freeze the contents on the first attempt so a reload cannot duplicate a previous payment. */
    public record Entry(UUID uuid, String name, List<Slot> rewards, int delivered, boolean processing) {
        public Entry {
            Objects.requireNonNull(uuid);
            Objects.requireNonNull(name);
            rewards = List.copyOf(rewards);
            if (rewards.size() > MAX_SLOTS || delivered < 0 || delivered > rewards.size()
                    || processing && delivered == rewards.size()) throw new IllegalArgumentException("Invalid payout progress");
        }

        Status status() {
            if (processing) return Status.REVIEW;
            if (delivered == 0) return Status.RESERVED;
            return delivered == rewards.size() ? Status.GRANTED : Status.PENDING;
        }
    }

    @FunctionalInterface
    public interface Save {
        void write(List<Entry> players) throws IOException;
    }

    private final int limit;
    private final List<Slot> rewards;
    private final List<Entry> players;
    private final Save save;
    private final boolean enrollmentOpen;

    public WelcomeRewards(int limit, List<Slot> rewards, List<Entry> players, Save save, boolean enrollmentOpen) {
        if (limit < 0 || rewards.size() > MAX_SLOTS) throw new IllegalArgumentException("Invalid welcome reward settings");
        var ids = new HashSet<UUID>();
        for (Entry entry : players) {
            if (!ids.add(entry.uuid())) throw new IllegalArgumentException("Duplicate welcome reward UUID");
        }
        this.limit = limit;
        this.rewards = List.copyOf(rewards);
        this.players = new ArrayList<>(players);
        this.save = save;
        this.enrollmentOpen = enrollmentOpen;
    }

    private int index(UUID id) {
        for (int i = 0; i < players.size(); i++) if (players.get(i).uuid().equals(id)) return i;
        return -1;
    }

    public void reserve(UUID id, String name) throws IOException {
        if (!enrollmentOpen || players.size() >= limit || rewards.isEmpty() || index(id) >= 0) return;
        var next = new ArrayList<>(players);
        var entry = new Entry(id, name, List.of(), 0, false);
        next.add(entry);
        save.write(List.copyOf(next));
        players.add(entry);
    }

    public Preview preview(UUID id) {
        int i = index(id);
        int remaining = enrollmentOpen ? Math.max(0, limit - players.size()) : 0;
        if (i < 0) {
            if (limit == 0 || rewards.isEmpty()) return Preview.DISABLED;
            return new Preview(0, remaining, limit, remaining > 0 ? Status.AVAILABLE : Status.CLOSED, rewards);
        }
        Entry entry = players.get(i);
        var contents = entry.rewards().isEmpty() ? rewards : entry.rewards();
        if (contents.isEmpty()) return Preview.DISABLED;
        return new Preview(i + 1, remaining, Math.max(players.size(), limit), entry.status(), contents);
    }

    private void record(int index, Entry next) throws IOException {
        var updated = new ArrayList<>(players);
        updated.set(index, next);
        save.write(List.copyOf(updated));
        players.set(index, next);
    }

    public Result claim(UUID id, boolean hasIsland, Function<Slot, WelcomePayout.Status> check,
                        Function<Slot, WelcomePayout.Status> deliver) throws IOException {
        int i = index(id);
        if (i < 0) return Result.NOT_ELIGIBLE;
        Entry entry = players.get(i);
        if (entry.processing()) return Result.REVIEW;
        if (entry.status() == Status.GRANTED) return Result.ALREADY_CLAIMED;
        if (!hasIsland) return Result.NO_ISLAND;
        List<Slot> contents = preview(id).slots();
        if (contents.isEmpty()) return Result.UNAVAILABLE;

        // Validate the entire remainder first, including space for items and currency support.
        for (int n = entry.delivered(); n < contents.size(); n++) {
            var validation = check.apply(contents.get(n));
            if (validation != WelcomePayout.Status.READY) return failure(validation);
        }
        for (int n = entry.delivered(); n < contents.size(); n++) {
            // Persist before the external side effect. Never retry an ambiguous transaction on a reconnect.
            record(i, new Entry(id, entry.name(), contents, n, true));
            var outcome = deliver.apply(contents.get(n));
            if (outcome == WelcomePayout.Status.UNCERTAIN) return Result.REVIEW;
            boolean success = outcome == WelcomePayout.Status.DELIVERED;
            record(i, new Entry(id, entry.name(), contents, success ? n + 1 : n, false));
            if (!success) return failure(outcome);
        }
        return Result.SUCCESS;
    }

    private static Result failure(WelcomePayout.Status status) {
        return switch (status) {
            case FULL -> Result.FULL;
            case INVALID -> Result.INVALID;
            case UNCERTAIN -> Result.REVIEW;
            default -> Result.UNAVAILABLE;
        };
    }
}
