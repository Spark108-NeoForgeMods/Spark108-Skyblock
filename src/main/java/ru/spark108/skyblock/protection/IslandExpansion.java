package ru.spark108.skyblock.protection;

import net.minecraft.server.level.ServerPlayer;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.config.common.BorderConfig;
import ru.spark108.skyblock.config.common.BorderConfig.ExpansionOffer;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Supplier;

/** One live, single-use shop page per player. Only the server chooses prices, currency and radius. */
public final class IslandExpansion {
    public static final int PAGE_SIZE = 4;
    public static final int MAX_CURRENCY = 128;
    private static final int QUOTE_TICKS = 20 * 120;
    private static final Map<ServerPlayer, Quote> QUOTES = new WeakHashMap<>();

    private IslandExpansion() {}

    public enum Status {
        READY, BOUGHT, OWNER, SHARED, FIXED, UNLIMITED, LIMIT, EMPTY, UNAVAILABLE, CURRENCY,
        INVALID_PRICE, INSUFFICIENT, STALE, FAILED
    }

    /** Currency is the name resolved by EconomyAPI. The balance is NaN if it cannot be read. */
    public record Offer(int radius, double price, String currency, double balance, Status status) {}

    public record Page(UUID team, int page, int total, int radius, int bonus, UUID token,
                       Status status, List<Offer> offers) {
        public Page {
            if (total < 0 || page < 0 || page > (total - 1) / PAGE_SIZE
                    || offers.size() != Math.min(PAGE_SIZE, total - page * PAGE_SIZE)) {
                throw new IllegalArgumentException("Invalid expansion page");
            }
            offers = List.copyOf(offers);
        }
    }

    private record Quote(Page view, List<ExpansionOffer> prices, String provider, int created) {
        boolean matches(UUID token, int page, int slot, Team team, ExpansionEconomy money, int tick) {
            var policy = team.policy();
            return view.token().equals(token) && view.team().equals(team.getId()) && view.page() == page
                    && slot >= 0 && slot < view.offers().size() && tick - created < QUOTE_TICKS
                    && policy.radius() == view.radius() && policy.purchasedRadius() == view.bonus()
                    && provider.equals(money.provider());
        }
    }

    /** Keep the configured order, including different payment options for the same bonus. */
    static List<ExpansionOffer> catalogue(List<ExpansionOffer> offers) {
        return offers.stream().filter(Objects::nonNull)
                .filter(row -> row.radius() > 0 && row.radius() < IslandBounds.MAX_RADIUS)
                .filter(row -> Double.isFinite(row.price()) && row.price() > 0)
                .filter(row -> row.currency() != null && !row.currency().isBlank()
                        && row.currency().length() <= MAX_CURRENCY)
                .map(row -> new ExpansionOffer(row.radius(), row.price(), row.currency().strip()))
                .toList();
    }

    /**
     * Compatibility hook for trusted server shops that supply an absolute target and a default-currency price.
     * The menu uses server quotes instead, and never accepts a price from a client.
     */
    @Deprecated
    public static boolean purchase(ServerPlayer player, int radius, double price) {
        if (!player.server.isSameThread() || radius < 1 || radius > IslandBounds.MAX_RADIUS
                || !Double.isFinite(price) || price <= 0) return false;
        var data = SkyblockSavedData.get(player.serverLevel());
        if (!data.hasSeparateIslandWorlds()) return false;
        Team team = data.getTeamFromPlayer(player);
        if (team == null || team.isSpawn() || !team.policy().isOwner(player.getUUID())) return false;
        IslandAccess.refresh(player.server, team);
        int delta = radius - team.policy().radius();
        if (!team.policy().canPurchase(delta)) return false;
        ExpansionEconomy money = ExpansionEconomy.current();
        if (money == null) return false;
        String currency = money.currency("auto");
        return currency != null && charge(player, team, money, delta, price, currency) == Status.BOUGHT;
    }

    public static Page browse(ServerPlayer player, UUID team, int page) {
        return process(player, team, page, null, -1);
    }

    public static Page buy(ServerPlayer player, UUID team, int page, UUID token, int slot) {
        return process(player, team, page, Objects.requireNonNull(token), slot);
    }

    private static Page process(ServerPlayer player, UUID id, int page, @Nullable UUID token, int slot) {
        if (!player.server.isSameThread()) throw new IllegalStateException("Shop must run on the server thread");
        // Consume before calling the economy provider, including on failure or a duplicate packet.
        Quote previous = QUOTES.remove(player);
        var data = SkyblockSavedData.get(player.serverLevel());
        if (!data.hasSeparateIslandWorlds()) return unavailable(id, null, Status.SHARED);
        Team team = data.getTeam(id);
        if (team == null || team.isSpawn() || !team.hasPlayer(player) || !team.policy().isOwner(player.getUUID())
                || !PermissionBridge.canView(player, team)) return unavailable(id, null, Status.OWNER);
        IslandAccess.refresh(player.server, team);
        IslandPolicy policy = team.policy();
        if (policy.adminRadius() != 0) return unavailable(id, policy, Status.FIXED);
        if (policy.radius() >= policy.maxRadius()) return unavailable(id, policy, Status.LIMIT);
        var prices = catalogue(BorderConfig.expansionOffers);
        if (prices.isEmpty()) return unavailable(id, policy, Status.EMPTY);
        ExpansionEconomy money = ExpansionEconomy.current();
        if (money == null) return unavailable(id, policy, Status.UNAVAILABLE);
        int tick = player.server.getTickCount();
        Status result = token == null ? Status.READY : Status.STALE;
        if (token != null && previous != null && previous.matches(token, page, slot, team, money, tick)) {
            int index = page * PAGE_SIZE + slot;
            if (index < prices.size() && prices.get(index).equals(previous.prices().get(slot))) {
                result = pay(player, team, money, prices.get(index), previous.view().offers().get(slot));
            }
        }

        int current = Math.clamp(page, 0, (prices.size() - 1) / PAGE_SIZE);
        int start = current * PAGE_SIZE;
        var entries = List.copyOf(prices.subList(start, start + Math.min(PAGE_SIZE, prices.size() - start)));
        Map<String, Double> balances = new HashMap<>();
        var offers = entries.stream().map(row -> {
            String name = money.currency(row.currency());
            boolean known = name != null && !name.isBlank() && name.length() <= MAX_CURRENCY;
            double balance = known ? balances.computeIfAbsent(name, key -> money.balance(player, key)) : Double.NaN;
            Status state = !policy.canPurchase(row.radius()) ? Status.LIMIT : !known ? Status.CURRENCY
                    : !money.validAmount(row.price()) ? Status.INVALID_PRICE
                    : !Double.isFinite(balance) ? Status.UNAVAILABLE
                    : balance < row.price() ? Status.INSUFFICIENT : Status.READY;
            return new Offer(row.radius(), row.price(), known ? name : row.currency(), balance, state);
        }).toList();
        var view = new Page(id, current, prices.size(), policy.radius(), policy.purchasedRadius(),
                UUID.randomUUID(), result, offers);
        QUOTES.put(player, new Quote(view, entries, money.provider(), tick));
        return view;
    }

    private static Status pay(ServerPlayer player, Team team, ExpansionEconomy money,
                              ExpansionOffer price, Offer displayed) {
        if (displayed.status() != Status.READY) return displayed.status();
        if (!team.policy().canPurchase(price.radius())) return Status.LIMIT;
        if (!displayed.currency().equals(money.currency(price.currency())) || !money.validAmount(price.price())) {
            return Status.STALE;
        }
        return charge(player, team, money, price.radius(), price.price(), displayed.currency());
    }

    private static Status charge(ServerPlayer player, Team team, ExpansionEconomy money,
                                 int blocks, double price, String currency) {
        if (!SkyblockSavedData.canSavePurchase(player.server)) return Status.FAILED;
        Status status = charge(team.policy(), blocks, () -> money.withdraw(player, price, currency));
        if (status == Status.BOUGHT) {
            SkyBlock.getLogger().info("Island {} purchased +{} radius (total purchased {}), payer {}, price {} {}",
                    team.getId(), blocks, team.policy().purchasedRadius(), player.getUUID(), price, currency);
            team.updateLastChanged();
            SkyblockSavedData.get(player.serverLevel()).saveAfterPurchase(player.server);
        }
        return status;
    }

    static Status charge(IslandPolicy policy, int blocks, Supplier<ExpansionEconomy.Payment> withdraw) {
        if (!policy.canPurchase(blocks)) return Status.LIMIT;
        // The provider checks the live account and withdraws in a single operation.
        return switch (withdraw.get()) {
            case INSUFFICIENT -> Status.INSUFFICIENT;
            case FAILED -> Status.FAILED;
            case PAID -> {
                policy.purchase(blocks);
                yield Status.BOUGHT;
            }
        };
    }

    private static Page unavailable(UUID team, @Nullable IslandPolicy policy, Status status) {
        return new Page(team, 0, 0, policy == null ? 0 : policy.radius(), policy == null ? 0 : policy.purchasedRadius(),
                new UUID(0, 0), status, List.of());
    }
}
