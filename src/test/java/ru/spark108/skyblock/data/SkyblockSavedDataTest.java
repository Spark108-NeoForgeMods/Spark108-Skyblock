package ru.spark108.skyblock.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.config.common.WorldConfig;
import ru.spark108.skyblock.world.IslandPos;
import ru.spark108.skyblock.world.IslandWorldSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SkyblockSavedDataTest {

    private static SkyblockSavedData sharedWorld() {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray(SkyblockSavedData.SPIRAL_STATE, new int[]{0, 0, 0, -1});
        return SkyblockSavedData.load(tag, false);
    }

    private static Team add(SkyblockSavedData data, String name, UUID id) {
        Team team = new Team(data, IslandPos.CENTERED, id);
        team.setName(name);
        data.registry.add(team);
        return team;
    }

    @Test
    void questRewardsAboveTheCeilingAreStillRecordedAndRestoredWithTheIslandPurchases() {
        var data = SkyblockSavedData.load(new CompoundTag(), true);
        UUID owner = UUID.randomUUID();
        var island = add(data, "Home", UUID.randomUUID());
        island.setPlayers(List.of(owner));
        var policy = island.policy();
        var tag = policy.save(null);
        tag.putInt("bonus", 5);
        policy.load(tag, island.getPlayers());
        assertTrue(data.grantQuestRadius(owner, 870));
        assertEquals(1000, policy.radius());
        assertFalse(data.grantQuestRadius(owner, 200));
        assertFalse(policy.canPurchase(1));
        var saved = fromDisk(data);
        var restored = saved.getTeam(island.getId()).policy();
        assertEquals(1070, saved.getOrCreateMetaInfo(owner).questRadius());
        assertEquals(1070, restored.questRadius());
        assertEquals(5, restored.purchasedRadius());
        assertEquals(1000, restored.radius());
    }

    @Test
    void rewardsWaitForOwnershipAndNeverMovePurchasedBlocksToTheNextIsland() {
        var data = SkyblockSavedData.load(new CompoundTag(), true);
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), guest = UUID.randomUUID();
        assertFalse(data.grantQuestRadius(first, 7));
        data = fromDisk(data);
        assertEquals(7, data.getOrCreateMetaInfo(first).questRadius());

        var island = add(data, "Home", UUID.randomUUID());
        island.setPlayers(List.of(first, second));
        assertEquals(135, island.policy().radius());
        assertFalse(data.grantQuestRadius(second, 2));
        assertFalse(data.grantQuestRadius(guest, 20));
        assertTrue(data.grantQuestRadius(first, 3));
        assertEquals(138, island.policy().radius());
        var tag = island.policy().save(null);
        tag.putInt("bonus", 5);
        island.policy().load(tag, island.getPlayers());
        assertEquals(143, island.policy().radius());
        var snapshot = SkyblockSavedData.load(data.saveForPlayer(second), true);
        assertFalse(snapshot.metaInfo.containsKey(first));
        assertEquals(10, snapshot.getTeam(island.getId()).policy().questRadius());
        assertEquals(5, snapshot.getTeam(island.getId()).policy().purchasedRadius());

        data = fromDisk(data);
        island = data.getTeam(island.getId());
        assertEquals(143, island.policy().radius());
        island.removePlayer(first);
        assertTrue(island.policy().isOwner(second));
        assertEquals(135, island.policy().radius());
        assertEquals(5, island.policy().purchasedRadius());
        assertEquals(2, island.policy().questRadius());
        var another = add(data, "New", UUID.randomUUID());
        another.setPlayers(List.of(first));
        assertEquals(138, another.policy().radius());
        assertEquals(0, another.policy().purchasedRadius());

        assertTrue(data.deleteTeam(island.getId()));
        data = fromDisk(data);
        assertNull(data.getTeam(island.getId()));
        var replacement = add(data, "Home", UUID.randomUUID());
        replacement.setPlayers(List.of(second));
        assertEquals(0, replacement.policy().purchasedRadius());
        assertEquals(130, replacement.policy().radius());
    }

    @Test
    void islandsUseDistinctWorldKeysAndShareTheNetherByDefault() {
        SkyblockSavedData data = SkyblockSavedData.load(new CompoundTag(), true);
        Team first = add(data, "Alpha", UUID.randomUUID());
        Team second = add(data, "Beta", UUID.randomUUID());
        Team spawn = add(data, "Spawn", SkyblockSavedData.SPAWN_ID);
        assertTrue(WorldConfig.DimensionPerTeam.enabled);
        assertFalse(WorldConfig.DimensionPerTeam.nether);
        assertEquals(first.getTeamOverworldLevelKey(), first.getTeamLevelKey());
        assertNotEquals(first.getTeamLevelKey(), second.getTeamLevelKey());
        assertEquals("spark108_skyblock:spawn", spawn.getTeamLevelKey().location().toString());
    }

    @Test
    void personalWorldOverridesStayWithinTheirDimensionAndSurviveClientSync() {
        var data = SkyblockSavedData.load(new CompoundTag(), true);
        Team first = add(data, "A", UUID.randomUUID());
        Team second = add(data, "B", UUID.randomUUID());
        var key = first.getTeamLevelKey().location();
        var other = second.getTeamLevelKey().location();
        var settings = new IslandWorldSettings(18000, "clear", ResourceLocation.parse("minecraft:desert"));
        first.setWorldSettings(key, settings);
        assertEquals(IslandWorldSettings.DEFAULT, first.worldSettings(first.getTeamNetherLevelKey().location()));
        assertEquals(IslandWorldSettings.DEFAULT, second.worldSettings(other));
        assertThrows(IllegalArgumentException.class, () -> first.setWorldSettings(other, settings));
        assertThrows(IllegalArgumentException.class, () -> first.setWorldSettings(Team.SPAWN_LEVEL_KEY.location(), settings));
        assertEquals(settings, Team.create(data, first.serializeNBT()).worldSettings(key));
        assertEquals(settings, Team.create(data, first.serializeNBT(UUID.randomUUID())).worldSettings(key));
        first.setWorldSettings(key, IslandWorldSettings.DEFAULT);
        assertFalse(first.serializeNBT().contains("world_settings"));
    }

    @Test
    void spawnCannotBeDeletedByNameOrId() {
        SkyblockSavedData data = sharedWorld();
        Team spawn = add(data, "Spawn", SkyblockSavedData.SPAWN_ID);
        assertFalse(data.deleteTeam("sPaWn"));
        assertFalse(data.deleteTeam(spawn.getId()));
        assertSame(spawn, data.getSpawn());
    }

    @Test
    void clearSkipsSpawnOccupiedAndVetoedTeamsAndUpdatesAllIndexes() {
        SkyblockSavedData data = sharedWorld();
        Team spawn = add(data, "Spawn", SkyblockSavedData.SPAWN_ID);
        Team occupied = add(data, "Occupied", UUID.randomUUID());
        occupied.getPlayers().add(UUID.randomUUID());
        Team empty = add(data, "Empty", UUID.randomUUID());
        Team vetoed = add(data, "Vetoed", UUID.randomUUID());
        data.setDirty(false);

        List<Team> checked = new ArrayList<>();
        assertEquals(1, data.deleteEmptyTeams(team -> {
            checked.add(team);
            return team != vetoed;
        }));
        assertEquals(2, checked.size());
        assertTrue(checked.containsAll(List.of(empty, vetoed)));
        assertSame(spawn, data.getSpawn());
        assertSame(occupied, data.getTeam(occupied.getId()));
        assertSame(vetoed, data.registry.getByPosition(IslandPos.CENTERED));
        assertNull(data.getTeam(empty.getId()));
        assertNull(data.getTeam("empty"));
        assertTrue(data.isDirty());
    }

    @Test
    void clearRechecksMembershipAfterEvent() {
        SkyblockSavedData data = sharedWorld();
        Team team = add(data, "New", UUID.randomUUID());
        assertEquals(0, data.deleteEmptyTeams(candidate -> {
            candidate.getPlayers().add(UUID.randomUUID());
            return true;
        }));
        assertSame(team, data.getTeam("New"));
    }

    @Test
    void deleteResetsPlayerMetadataWithoutMineMention() {
        SkyblockSavedData data = sharedWorld();
        Team spawn = add(data, "Spawn", SkyblockSavedData.SPAWN_ID);
        Team old = add(data, "Old", UUID.randomUUID());
        UUID player = UUID.randomUUID();
        old.getPlayers().add(player);
        data.getOrCreateMetaInfo(player).setTeamId(old.getId());
        assertTrue(data.deleteTeam("Old"));
        assertTrue(spawn.hasPlayer(player));
        assertEquals(spawn.getId(), data.getOrCreateMetaInfo(player).getTeamId());
    }

    @Test
    void networkDataOnlyIncludesRecipientAndDiskKeepsAllPlayers() {
        for (boolean multi : List.of(false, true)) {
            SkyblockSavedData data = multi ? SkyblockSavedData.load(new CompoundTag(), true) : sharedWorld();
            UUID recipient = UUID.randomUUID();
            UUID other = UUID.randomUUID();
            Team team = add(data, "Island", UUID.randomUUID());
            team.setLastSeen(42L);
            team.getPlayers().add(recipient);
            data.getOrCreateMetaInfo(recipient).setTeamId(team.getId());
            data.getOrCreateMetaInfo(other).addInvite(team.getId());

            CompoundTag packet = data.saveForPlayer(recipient);
            assertEquals(multi, packet.getBoolean("MultiDimensional"));
            SkyblockSavedData client = SkyblockSavedData.load(packet, multi);
            assertEquals(1, client.metaInfo.size());
            assertEquals(42L, client.getTeamFromPlayer(recipient).getLastSeen());
            assertFalse(client.metaInfo.containsKey(other));
            assertTrue(data.saveForPlayer(UUID.randomUUID()).getList(SkyblockSavedData.META_INFO, Tag.TAG_COMPOUND).isEmpty());

            CompoundTag disk = data.save(new CompoundTag(), null);
            SkyblockSavedData restored = SkyblockSavedData.load(disk, multi);
            assertEquals(2, restored.metaInfo.size());
            assertTrue(restored.hasInvites(other));
        }
    }

    private static SkyblockSavedData fromDisk(SkyblockSavedData data) {
        return SkyblockSavedData.factory().deserializer().apply(data.save(new CompoundTag(), null), null);
    }

    @Test
    void restoresOwnersAndMembersBeforeFirstSyncWithoutChangingTheirMetadata() {
        for (boolean multi : List.of(false, true)) {
            SkyblockSavedData data = multi ? SkyblockSavedData.load(new CompoundTag(), true) : sharedWorld();
            Team spawn = add(data, "Spawn", SkyblockSavedData.SPAWN_ID);
            Team team = add(data, "Island", UUID.randomUUID());
            UUID owner = UUID.randomUUID(), member = UUID.randomUUID(), invite = UUID.randomUUID();
            team.getPlayers().addAll(List.of(owner, member));
            spawn.getPlayers().addAll(List.of(SkyblockSavedData.SPAWN_ID, owner));
            SkyMeta meta = data.getOrCreateMetaInfo(owner);
            meta.addInvite(invite);
            meta.addPreviousTeamId(UUID.randomUUID());
            meta.setLastTeleport(SkyMeta.TeleportType.HOME, 4567L);
            CompoundTag expected = meta.save();
            expected.putUUID("team_id", team.getId());

            SkyblockSavedData loaded = fromDisk(data);
            assertTrue(loaded.isDirty());
            assertEquals(expected, loaded.metaInfo.get(owner).save());
            assertEquals(team.getId(), loaded.metaInfo.get(member).getTeamId());
            assertFalse(loaded.getSpawn().hasPlayer(owner));
            assertTrue(loaded.getSpawn().hasPlayer(SkyblockSavedData.SPAWN_ID));
            assertTrue(loaded.getTeam(team.getId()).policy().isOwner(owner));
            SkyblockSavedData snapshot = SkyblockSavedData.load(loaded.saveForPlayer(owner), multi);
            assertEquals(expected, snapshot.metaInfo.get(owner).save());
            assertFalse(snapshot.metaInfo.containsKey(member));
            SkyblockSavedData reloaded = fromDisk(loaded);
            assertEquals(team.getId(), reloaded.getTeamFromPlayer(owner).getId());
            assertFalse(reloaded.isDirty());
        }
    }

    @Test
    void missingOrMalformedNestedUuidsDoNotPreventWorldLoad() {
        SkyblockSavedData data = sharedWorld();
        Team team = add(data, "Island", UUID.randomUUID());
        UUID player = UUID.randomUUID();
        team.getPlayers().add(player);
        data.getOrCreateMetaInfo(player);
        CompoundTag tag = data.save(new CompoundTag(), null);
        CompoundTag meta = tag.getList(SkyblockSavedData.META_INFO, Tag.TAG_COMPOUND)
                .getCompound(0).getCompound(SkyblockSavedData.META);
        meta.remove("owner_id");
        meta.remove("team_id");
        for (int i = 0; i < 2; i++) {
            SkyblockSavedData loaded = SkyblockSavedData.factory().deserializer().apply(tag, null);
            assertEquals(player, loaded.metaInfo.get(player).getOwner());
            assertEquals(team.getId(), loaded.metaInfo.get(player).getTeamId());
            meta.putString("team_id", "invalid");
            meta.putUUID("owner_id", UUID.randomUUID());
        }
    }

    @Test
    void staleMetadataCannotGrantMembershipAndUniqueMembershipRepairsOnDemand() {
        SkyblockSavedData data = sharedWorld();
        Team own = add(data, "A", UUID.randomUUID());
        Team foreign = add(data, "B", UUID.randomUUID());
        UUID player = UUID.randomUUID();
        SkyMeta meta = data.getOrCreateMetaInfo(player);
        meta.setTeamId(foreign.getId());
        assertNull(data.getTeamFromPlayer(player));
        assertFalse(data.hasPlayerTeam(player));
        assertEquals(SkyblockSavedData.SPAWN_ID, meta.getTeamId());
        own.getPlayers().add(player);
        meta.setTeamId(foreign.getId());
        assertSame(own, data.getTeamFromPlayer(player));
        assertEquals(own.getId(), meta.getTeamId());
    }

    @Test
    void conflictingRostersDoNotChooseAnIslandOrAllowAnotherJoin() {
        SkyblockSavedData data = sharedWorld();
        UUID player = UUID.randomUUID();
        Team a = add(data, "A", UUID.randomUUID());
        Team b = add(data, "B", UUID.randomUUID());
        a.getPlayers().add(player);
        b.getPlayers().add(player);
        SkyblockSavedData loaded = fromDisk(data);
        assertNull(loaded.getTeamFromPlayer(player));
        assertTrue(loaded.hasPlayerTeam(player));
        assertFalse(loaded.removePlayerFromTeam(player));
        assertFalse(loaded.metaInfo.containsKey(player));
        loaded.getOrCreateMetaInfo(player).setTeamId(b.getId());
        assertEquals(b.getId(), fromDisk(loaded).getTeamFromPlayer(player).getId());
    }
}
