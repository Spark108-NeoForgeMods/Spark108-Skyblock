package ru.spark108.skyblock.welcome;

import com.google.gson.Gson;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.WelcomePayout;
import ru.spark108.skyblock.welcome.WelcomeRewards.Entry;
import ru.spark108.skyblock.welcome.WelcomeRewards.Preview;
import ru.spark108.skyblock.welcome.WelcomeRewards.Result;
import ru.spark108.skyblock.welcome.WelcomeRewards.Slot;
import ru.spark108.skyblock.welcome.WelcomeRewards.Status;
import ru.spark108.skyblock.world.IslandPos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static ru.spark108.skyblock.protection.WelcomePayout.Status.*;

class WelcomeRewardsTest {
    private static final Slot COINS = new Slot("", 0, "coins", 500);
    private static final Slot DIAMONDS = new Slot("minecraft:diamond", 3, "", 0);
    private static final List<Slot> REWARDS = List.of(COINS, DIAMONDS);
    private static final Function<Slot, WelcomePayout.Status> NEVER = slot -> fail("Unexpected payout step: " + slot);
    private static final Gson JSON = new Gson();

    @TempDir Path directory;
    private final UUID player = UUID.randomUUID();
    private final List<Slot> delivered = new ArrayList<>();

    private List<Entry> read() throws IOException {
        Path roster = directory.resolve("first_players.json");
        return Files.exists(roster) ? List.of(JSON.fromJson(Files.readString(roster), Entry[].class)) : List.of();
    }

    private void save(List<Entry> players) throws IOException {
        Files.writeString(directory.resolve("first_players.json"), JSON.toJson(players));
    }

    private WelcomeRewards open(int limit, List<Slot> slots, boolean enrollment) throws IOException {
        return new WelcomeRewards(limit, slots, read(), this::save, enrollment);
    }

    private WelcomePayout.Status deliver(Slot slot) {
        delivered.add(slot);
        return DELIVERED;
    }

    @Test
    void onlyTheFirstFiveDistinctPlayersReservePlacesAndClaimingDoesNotFreeOne() throws IOException {
        var book = open(5, REWARDS, true);
        assertEquals(new Preview(0, 5, 5, Status.AVAILABLE, REWARDS), book.preview(player));
        assertTrue(read().isEmpty());
        book.reserve(player, "First");
        book.reserve(player, "Renamed");
        for (int i = 2; i <= 5; i++) {
            UUID next = UUID.randomUUID();
            book.reserve(next, "Player" + i);
            assertEquals(new Preview(i, 5 - i, 5, Status.RESERVED, REWARDS), book.preview(next));
        }
        assertEquals(new Entry(player, "First", List.of(), 0, false), read().getFirst());
        UUID sixth = UUID.randomUUID();
        book.reserve(sixth, "Sixth");
        assertEquals(new Preview(0, 0, 5, Status.CLOSED, REWARDS), book.preview(sixth));
        assertEquals(Result.NOT_ELIGIBLE, book.claim(sixth, true, NEVER, NEVER));
        assertEquals(Result.SUCCESS, book.claim(player, true, slot -> READY, this::deliver));
        var restarted = open(5, REWARDS, true);
        restarted.reserve(sixth, "Sixth");
        assertEquals(5, read().size());
        assertEquals(Status.CLOSED, restarted.preview(sixth).status());
        assertEquals(Status.GRANTED, restarted.preview(player).status());
        assertEquals(Result.ALREADY_CLAIMED, restarted.claim(player, true, NEVER, NEVER));
        assertEquals(REWARDS, delivered);
    }

    @Test
    void raisingTheLimitAddsPlacesButLoweringOrClosingItDoesNotEvictEarlierPlayers() throws IOException {
        UUID second = UUID.randomUUID();
        var book = open(1, REWARDS, true);
        book.reserve(player, "First");
        assertEquals(Status.CLOSED, book.preview(second).status());
        var expanded = open(12, REWARDS, true);
        expanded.reserve(second, "Second");
        assertEquals(new Preview(2, 10, 12, Status.RESERVED, REWARDS), expanded.preview(second));
        var reduced = open(1, REWARDS, true);
        assertEquals(new Preview(2, 0, 2, Status.RESERVED, REWARDS), reduced.preview(second));
        var closed = open(0, REWARDS, false);
        assertEquals(Result.SUCCESS, closed.claim(second, true, slot -> READY, this::deliver));
        assertEquals(Status.RESERVED, closed.preview(player).status());
        assertEquals(REWARDS, delivered);
    }

    @Test
    void disabledEmptyAndClosedBooksNeverEnrollOrPay() throws IOException {
        var disabled = open(0, REWARDS, true);
        var empty = open(5, List.of(), true);
        var closed = open(5, REWARDS, false);
        for (var book : List.of(disabled, empty, closed)) {
            book.reserve(player, "First");
            assertEquals(Result.NOT_ELIGIBLE, book.claim(player, true, NEVER, NEVER));
        }
        assertEquals(Preview.DISABLED, disabled.preview(player));
        assertEquals(Preview.DISABLED, empty.preview(player));
        assertEquals(Status.CLOSED, closed.preview(player).status());
        assertTrue(read().isEmpty());
    }

    @Test
    void firstInstallOnlyOpensEnrollmentOnAWorldWithoutPlayerSaves() throws IOException {
        Path playerData = directory.resolve("playerdata");
        assertTrue(WelcomeConfig.clean(playerData));
        Files.createDirectory(playerData);
        assertTrue(WelcomeConfig.clean(playerData));
        Files.createFile(playerData.resolve(player + ".dat"));
        assertFalse(WelcomeConfig.clean(playerData));
        var book = open(5, REWARDS, WelcomeConfig.clean(playerData));
        book.reserve(player, "Returning");
        assertEquals(Status.CLOSED, book.preview(player).status());
        assertTrue(read().isEmpty());
    }

    @Test
    void aBrokenPlayerDataDirectoryDoesNotCountAsANewWorld() throws IOException {
        Path file = Files.createFile(directory.resolve("playerdata"));
        assertThrows(IOException.class, () -> WelcomeConfig.clean(file));
    }

    @Test
    void replacingTheWorldResetsTheGreetingButKeepsBothGrantedAndUnclaimedPlaces() throws IOException {
        UUID second = UUID.randomUUID();
        var oldWorld = SkyblockSavedData.load(new CompoundTag(), true);
        oldWorld.getOrCreateMetaInfo(player).acceptWelcome();
        var book = open(2, REWARDS, true);
        book.reserve(player, "First");
        book.reserve(second, "Second");
        assertEquals(Result.SUCCESS, book.claim(player, true, slot -> READY, this::deliver));

        var newWorld = SkyblockSavedData.load(new CompoundTag(), true);
        assertTrue(newWorld.getOrCreateMetaInfo(player).needsWelcome(false));
        var afterWipe = open(2, REWARDS, true);
        afterWipe.reserve(player, "First");
        UUID newcomer = UUID.randomUUID();
        afterWipe.reserve(newcomer, "Newcomer");
        assertEquals(Result.ALREADY_CLAIMED, afterWipe.claim(player, true, NEVER, NEVER));
        assertEquals(Status.CLOSED, afterWipe.preview(newcomer).status());
        assertEquals(new Preview(2, 0, 2, Status.RESERVED, REWARDS), afterWipe.preview(second));
        assertEquals(Result.NO_ISLAND, afterWipe.claim(second, false, NEVER, NEVER));
        assertEquals(REWARDS, delivered);
    }

    @Test
    void manualClaimRequiresCurrentMembershipAndDoesNotRequireOwnership() throws IOException {
        var book = open(1, REWARDS, true);
        book.reserve(player, "Member");
        var empty = SkyblockSavedData.load(new CompoundTag(), true);
        var spawn = new Team(empty, IslandPos.CENTERED, SkyblockSavedData.SPAWN_ID);
        spawn.setName("Spawn");
        spawn.getPlayers().add(player);
        var island = new Team(empty, IslandPos.CENTERED);
        island.setName("Island");
        UUID owner = UUID.randomUUID();
        island.setPlayers(List.of(owner));
        var teams = new ListTag();
        teams.add(spawn.serializeNBT());
        teams.add(island.serializeNBT());
        var tag = new CompoundTag();
        tag.put(SkyblockSavedData.ISLANDS, teams);
        var data = SkyblockSavedData.load(tag, true);
        var meta = data.getOrCreateMetaInfo(player);
        meta.acceptWelcome();
        meta.addInvite(island.getId());
        meta.setTeamId(island.getId());
        assertEquals(Result.NO_ISLAND, book.claim(player, WelcomeService.hasIsland(data, player), NEVER, NEVER));
        Team current = data.getTeam(island.getId());
        current.setPlayers(List.of(owner, player));
        assertTrue(current.policy().isOwner(owner));
        assertTrue(WelcomeService.hasIsland(data, player));
        current.setPlayers(List.of(owner));
        assertEquals(Result.NO_ISLAND, book.claim(player, WelcomeService.hasIsland(data, player), NEVER, NEVER));
        current.setPlayers(List.of(owner, player));
        assertEquals(Status.RESERVED, book.preview(player).status());
        assertEquals(Result.SUCCESS, book.claim(player, WelcomeService.hasIsland(data, player), slot -> READY, this::deliver));
        assertEquals(REWARDS, delivered);
    }

    @Test
    void validatesEveryRemainingSlotBeforeTheFirstSideEffect() throws IOException {
        var book = open(1, REWARDS, true);
        book.reserve(player, "First");
        assertEquals(Result.NO_ISLAND, book.claim(player, false, NEVER, NEVER));
        assertEquals(Result.FULL, book.claim(player, true, slot -> slot.isCurrency() ? READY : FULL, NEVER));
        assertEquals(Result.INVALID, book.claim(player, true, slot -> INVALID, NEVER));
        assertEquals(Result.UNAVAILABLE, book.claim(player, true, slot -> UNAVAILABLE, NEVER));
        assertEquals(Status.RESERVED, book.preview(player).status());
        assertEquals(new Entry(player, "First", List.of(), 0, false), read().getFirst());
    }

    @Test
    void partialDeliveryKeepsOriginalSlotsAndRetriesOnlyTheMissingItemAfterRestart() throws IOException {
        var book = open(1, REWARDS, true);
        book.reserve(player, "First");
        assertEquals(Result.FULL, book.claim(player, true, slot -> READY,
                slot -> slot.isCurrency() ? deliver(slot) : FULL));
        assertEquals(List.of(COINS), delivered);
        assertEquals(new Entry(player, "First", REWARDS, 1, false), read().getFirst());

        var restarted = open(1, List.of(new Slot("", 0, "tokens", 100)), true);
        assertEquals(new Preview(1, 0, 1, Status.PENDING, REWARDS), restarted.preview(player));
        assertEquals(Result.NO_ISLAND, restarted.claim(player, false, NEVER, NEVER));
        assertEquals(Result.SUCCESS, restarted.claim(player, true, slot -> {
            assertEquals(DIAMONDS, slot);
            return READY;
        }, this::deliver));
        assertEquals(REWARDS, delivered);
        assertEquals(Result.ALREADY_CLAIMED, open(1, REWARDS, true).claim(player, true, NEVER, NEVER));
    }

    @Test
    void ambiguousTransferRequiresReviewEvenAfterRestart() throws IOException {
        var book = open(1, REWARDS, true);
        book.reserve(player, "First");
        assertEquals(Result.REVIEW, book.claim(player, true, slot -> READY, slot -> {
            assertEquals(Status.REVIEW, book.preview(player).status());
            delivered.add(slot);
            return UNCERTAIN;
        }));
        assertEquals(List.of(COINS), delivered);
        assertEquals(new Entry(player, "First", REWARDS, 0, true), read().getFirst());
        assertEquals(Result.REVIEW, book.claim(player, true, NEVER, NEVER));
        assertEquals(Result.REVIEW, open(1, REWARDS, true).claim(player, true, NEVER, NEVER));
    }

    @Test
    void failedReservationAndFailedWriteBeforePayoutDoNotAdvanceTheRoster() throws IOException {
        WelcomeRewards.Save failing = entries -> { throw new IOException("Storage unavailable"); };
        var book = new WelcomeRewards(1, REWARDS, List.of(), failing, true);
        assertThrows(IOException.class, () -> book.reserve(player, "First"));
        assertEquals(Status.AVAILABLE, book.preview(player).status());
        assertEquals(Result.NOT_ELIGIBLE, book.claim(player, true, NEVER, NEVER));

        open(1, REWARDS, true).reserve(player, "First");
        var reserved = new WelcomeRewards(1, REWARDS, read(), failing, true);
        assertThrows(IOException.class, () -> reserved.claim(player, true, slot -> READY, NEVER));
        assertEquals(Status.RESERVED, reserved.preview(player).status());
        assertEquals(Result.SUCCESS, open(1, REWARDS, true).claim(player, true, slot -> READY, this::deliver));
        assertEquals(REWARDS, delivered);
    }

    @Test
    void failedReceiptAfterPaymentPreservesTheInFlightRecordAndBlocksDuplicates() throws IOException {
        open(1, REWARDS, true).reserve(player, "First");
        var book = new WelcomeRewards(1, REWARDS, read(), entries -> {
            if (!entries.getFirst().processing()) throw new IOException("Receipt not saved");
            save(entries);
        }, true);
        assertThrows(IOException.class, () -> book.claim(player, true, slot -> READY, this::deliver));
        assertEquals(List.of(COINS), delivered);
        assertEquals(Status.REVIEW, book.preview(player).status());
        var restarted = open(1, REWARDS, true);
        restarted.reserve(player, "Renamed");
        assertEquals(Result.REVIEW, restarted.claim(player, true, NEVER, NEVER));
        assertEquals(new Entry(player, "First", REWARDS, 0, true), read().getFirst());
    }

    @Test
    void rejectsDuplicatePlayersImpossibleProgressAndOversizedPayouts() {
        var first = new Entry(player, "First", REWARDS, 1, false);
        var duplicate = new Entry(player, "Renamed", List.of(), 0, false);
        assertThrows(IllegalArgumentException.class, () -> new WelcomeRewards(5, REWARDS, List.of(first, duplicate), this::save, true));
        assertThrows(IllegalArgumentException.class, () -> new Entry(player, "First", REWARDS, -1, false));
        assertThrows(IllegalArgumentException.class, () -> new Entry(player, "First", REWARDS, 3, false));
        assertThrows(IllegalArgumentException.class, () -> new Entry(player, "First", REWARDS, 2, true));
        var tooMany = Collections.nCopies(WelcomeRewards.MAX_SLOTS + 1, DIAMONDS);
        assertThrows(IllegalArgumentException.class, () -> open(1, tooMany, true));
        assertThrows(IllegalArgumentException.class, () -> open(-1, REWARDS, true));
    }

    @Test
    void aSlotMustContainOnePositiveItemCountOrOneFiniteCurrencyAmount() {
        assertEquals(COINS, new Slot(null, 0, " coins ", 500));
        assertEquals(DIAMONDS, new Slot(" minecraft:diamond ", 3, null, 0));
        assertEquals("0.00001", new Slot(null, 0, "tokens", 0.00001).amountText());
        assertThrows(IllegalArgumentException.class, () -> new Slot("minecraft:diamond", 1, "coins", 100));
        assertThrows(IllegalArgumentException.class, () -> new Slot("minecraft:diamond", 0, null, 0));
        assertThrows(IllegalArgumentException.class, () -> new Slot("not an item", 1, null, 0));
        assertThrows(IllegalArgumentException.class, () -> new Slot(null, 0, " ", 1));
        for (double amount : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> new Slot(null, 0, "coins", amount));
        }
    }
}
