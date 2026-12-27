package ru.spark108.skyblock.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.config.common.WorldConfig;
import ru.spark108.skyblock.world.IslandPos;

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
}
