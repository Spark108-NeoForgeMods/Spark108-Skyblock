package ru.spark108.skyblock.util;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.IslandBounds;
import ru.spark108.skyblock.world.IslandPos;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class IslandSpawnTest {
    private static final IslandBounds AREA = new IslandBounds(0, 0, 8);
    private static final BlockPos HOME = new BlockPos(-1, 64, 1);
    private static final TemplatesConfig.Spawn FIRST = new TemplatesConfig.Spawn(HOME, WorldUtil.SpawnDirection.NORTH);
    private static final TemplatesConfig.Spawn SECOND = new TemplatesConfig.Spawn(HOME.east(), WorldUtil.SpawnDirection.WEST);

    @Test
    void oneDeterministicTemplatePointCanBeReplacedAndSurvivesSaving() {
        var data = SkyblockSavedData.load(new CompoundTag(), true);
        Team team = new Team(data, IslandPos.CENTERED);
        team.setPossibleSpawns(List.of(FIRST, SECOND));
        assertEquals(Set.of(SECOND), team.getPossibleSpawns());
        team.setPossibleSpawns(List.of(SECOND, FIRST));
        assertEquals(Set.of(SECOND), team.getPossibleSpawns());
        team.setPossibleSpawns(List.of(FIRST));
        Team loaded = Team.create(data, team.serializeNBT());
        assertEquals(FIRST, loaded.getSpawnPoint());
        assertEquals(Set.of(FIRST), loaded.getPossibleSpawns());
        assertEquals(Set.of(FIRST), loaded.getDefaultPossibleSpawns());
    }

    @Test
    void oldIslandRetainsTheLastManualPointAndLobbyRetainsAllPoints() {
        var data = SkyblockSavedData.load(new CompoundTag(), true);
        CompoundTag tag = new Team(data, IslandPos.CENTERED).serializeNBT();
        var original = new TemplatesConfig.Spawn(BlockPos.ZERO, WorldUtil.SpawnDirection.SOUTH);
        tag.put("spawns", points(original, SECOND, FIRST));
        tag.put("default_spawns", points(original));
        Team team = Team.create(data, tag);
        assertEquals(Set.of(FIRST), team.getPossibleSpawns());
        assertEquals(1, team.serializeNBT().getList("spawns", Tag.TAG_COMPOUND).size());

        tag.putUUID("team_id", SkyblockSavedData.SPAWN_ID);
        Team lobby = Team.create(data, tag);
        assertEquals(Set.of(original, SECOND, FIRST), lobby.getPossibleSpawns());
        assertEquals(Set.of(original), lobby.getDefaultPossibleSpawns());
    }

    @Test
    void emptyLegacyListFallsBackToTemplateThenCenter() {
        var data = SkyblockSavedData.load(new CompoundTag(), true);
        CompoundTag tag = new Team(data, IslandPos.CENTERED).serializeNBT();
        assertEquals(BlockPos.ZERO, Team.create(data, tag).getSpawnPoint().pos());
        tag.put("default_spawns", points(FIRST));
        assertEquals(FIRST, Team.create(data, tag).getSpawnPoint());
    }

    @Test
    void nearestFreePlatformWinsWithSameHeightPreferredOnTies() {
        assertEquals(Vec3.atBottomCenterOf(HOME.east()),
                find(HOME, 5, Set.of(HOME.east(), HOME.above(), HOME.below(), HOME.west(2))));
        assertEquals(Vec3.atBottomCenterOf(HOME.below(3)), find(HOME, 3, Set.of(HOME.below(3))));
        assertEquals(Vec3.atBottomCenterOf(HOME.east(2).north(2)),
                find(HOME, 4, Set.of(HOME.east(2).north(2), HOME.west(3))));
    }

    @Test
    void missingOrOutOfBoundsFloorsNeverReturnTheBrokenSpawn() {
        BlockPos edge = new BlockPos(7, 64, -8);
        assertNull(find(edge, 5, Set.of(edge.east(), edge.north(), edge.south(6))));
        assertNull(find(edge, 0, Set.of(edge.west())));
        assertEquals(Vec3.atBottomCenterOf(edge), find(edge, 0, Set.of(edge)));
        assertNull(IslandSpawn.nearest(HOME, 50, AREA, column -> Integer.MIN_VALUE,
                pos -> fail("An empty column must not trigger collision checks")));
    }

    private static Vec3 find(BlockPos origin, int radius, Set<BlockPos> safe) {
        return IslandSpawn.nearest(origin, radius, AREA, column -> 200,
                pos -> safe.contains(pos) ? Vec3.atBottomCenterOf(pos) : null);
    }

    private static ListTag points(TemplatesConfig.Spawn... points) {
        ListTag tags = new ListTag();
        for (var point : points) {
            CompoundTag tag = WorldUtil.blockPosToTag(point.pos());
            tag.putString("direction", point.direction().name());
            tags.add(tag);
        }
        return tags;
    }
}
