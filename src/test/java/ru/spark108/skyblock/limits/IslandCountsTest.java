package ru.spark108.skyblock.limits;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.protection.PistonPullSync;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class IslandCountsTest {
    private static final String MACHINE = "test:machine";
    private static final String PIPE = "test:pipe";
    private static final BlockLimit ONE = new BlockLimit(1, -1);

    @Test
    void movingBlockReservationsAreIdempotentAndCanBeReplaced() {
        var counts = new IslandCounts.Tally<String>();
        BlockPos first = new BlockPos(-1, -64, 15);
        counts.reserve(first, MACHINE);
        counts.reserve(first, MACHINE);
        counts.reserve(first.above(), MACHINE);
        assertEquals(2, counts.blocks.get(MACHINE));

        counts.reserve(first, PIPE);
        assertEquals(1, counts.blocks.get(MACHINE));
        assertEquals(1, counts.blocks.get(PIPE));
        assertSame(PIPE, counts.moving.get(first.asLong()));
        assertSame(MACHINE, counts.moving.get(first.above().asLong()));
    }

    @Test
    void movingWithinAChunkDoesNotConsumeAnAdditionalSlot() {
        var positions = List.of(new BlockPos(4, 0, 0), new BlockPos(5, 0, 0));
        assertTrue(IslandCounts.canMove(positions, Direction.EAST, pos -> MACHINE, Map.of(MACHINE, ONE),
                false, (chunk, block) -> fail("An internal move cannot increase usage")));
    }

    @Test
    void aStickyPistonCannotPullIntoAFullNegativeChunk() {
        var positions = List.of(new BlockPos(0, 40, -1));
        ChunkPos destination = new ChunkPos(-1, -1);
        assertFalse(IslandCounts.canMove(positions, Direction.WEST, pos -> MACHINE, Map.of(MACHINE, ONE),
                false, (chunk, block) -> destination.equals(chunk) ? 1 : 0));
        assertTrue(IslandCounts.canMove(positions, Direction.WEST, pos -> MACHINE, Map.of(MACHINE, ONE),
                false, (chunk, block) -> 0));
    }

    @Test
    void rejectedStickyPullRetractsOnlyTheHeadOnTheClient() {
        var sync = new PistonPullSync();
        BlockPos base = new BlockPos(14, 64, 0);
        BlockPos source = base.east(2);
        var rules = Map.of(MACHINE, new BlockLimit(2, -1));
        var destination = new ChunkPos(base);
        sync.beginEvent();
        boolean allowed = IslandCounts.canMove(List.of(source), Direction.WEST, pos -> MACHINE, rules, false,
                (chunk, block) -> destination.equals(chunk) ? 2 : 1);
        assertFalse(allowed);
        if (!allowed) sync.deny(base);
        assertEquals(PistonBaseBlock.TRIGGER_DROP, sync.clientAction(base, PistonBaseBlock.TRIGGER_CONTRACT));
        assertEquals(PistonBaseBlock.TRIGGER_CONTRACT, sync.clientAction(base.north(), PistonBaseBlock.TRIGGER_CONTRACT));
        assertEquals(PistonBaseBlock.TRIGGER_EXTEND, sync.clientAction(base, PistonBaseBlock.TRIGGER_EXTEND));
        assertEquals(PistonBaseBlock.TRIGGER_DROP, sync.clientAction(base, PistonBaseBlock.TRIGGER_DROP));
        assertEquals(PistonBaseBlock.TRIGGER_CONTRACT, new PistonPullSync().clientAction(base, PistonBaseBlock.TRIGGER_CONTRACT));

        sync.beginEvent();
        assertTrue(IslandCounts.canMove(List.of(source), Direction.WEST, pos -> MACHINE, rules, false,
                (chunk, block) -> 1));
        assertEquals(PistonBaseBlock.TRIGGER_CONTRACT, sync.clientAction(base, PistonBaseBlock.TRIGGER_CONTRACT));
    }

    @Test
    void aPushedGroupMustFitAsAWholeInTheDestinationChunk() {
        var positions = List.of(new BlockPos(15, 0, 0), new BlockPos(15, 1, 0));
        var rules = Map.of(MACHINE, new BlockLimit(3, -1));
        assertFalse(IslandCounts.canMove(positions, Direction.EAST, pos -> MACHINE, rules, false,
                (chunk, block) -> 2));
        assertTrue(IslandCounts.canMove(positions, Direction.EAST, pos -> MACHINE, rules, false,
                (chunk, block) -> 1));
    }

    @Test
    void oneBlockTypeCannotUseTheQuotaOfAnother() {
        BlockPos first = new BlockPos(15, 16, 0);
        var positions = List.of(first, first.above());
        var rules = Map.of(MACHINE, ONE, PIPE, ONE);
        assertFalse(IslandCounts.canMove(positions, Direction.EAST, pos -> pos.equals(first) ? MACHINE : PIPE,
                rules, false, (chunk, block) -> block.equals(PIPE) ? 1 : 0));
        assertTrue(IslandCounts.canMove(positions, Direction.EAST, pos -> pos.equals(first) ? MACHINE : PIPE,
                rules, false, (chunk, block) -> 0));
    }

    @Test
    void islandOnlyQuotaDoesNotBlockTransfersBetweenChunks() {
        var positions = List.of(new BlockPos(0, 0, 15));
        assertTrue(IslandCounts.canMove(positions, Direction.SOUTH, pos -> MACHINE,
                Map.of(MACHINE, new BlockLimit(-1, 0)), false, (chunk, block) -> 100));
        assertFalse(IslandCounts.canMove(positions, Direction.SOUTH, pos -> MACHINE,
                Map.of(MACHINE, new BlockLimit(0, -1)), false, (chunk, block) -> 0));
    }

    @Test
    void onlyWatchedBlocksArePausedDuringRecount() {
        var positions = List.of(new BlockPos(15, 0, 0));
        var rules = Map.of(MACHINE, ONE);
        assertFalse(IslandCounts.canMove(positions, Direction.EAST, pos -> MACHINE, rules, true, (chunk, block) -> 0));
        assertTrue(IslandCounts.canMove(positions, Direction.EAST, pos -> PIPE, rules, true, (chunk, block) -> 0));
    }
}
