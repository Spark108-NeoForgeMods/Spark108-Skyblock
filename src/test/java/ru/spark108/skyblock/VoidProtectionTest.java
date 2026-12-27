package ru.spark108.skyblock;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class VoidProtectionTest {

    @Test
    void prefersTheBlockDirectlyBelowThePlayerAtAnyBuildHeight() {
        for (int bottom : new int[]{-64, 0, -128}) {
            BlockPos origin = BlockPos.containing(-0.2, bottom, 1.8);
            assertEquals(new BlockPos(-1, bottom, 1), VoidProtection.findLanding(origin, pos -> true, pos -> true).orElseThrow());
        }
    }

    @Test
    void avoidsObstructionsAtFloorFeetAndHeadWithoutChangingHeight() {
        BlockPos origin = new BlockPos(-15, -64, 30);
        Set<BlockPos> blocked = Set.of(origin.above(2), origin.north(), origin.south().above(), origin.east());
        var landing = VoidProtection.findLanding(origin, pos -> !blocked.contains(pos), pos -> !blocked.contains(pos));
        assertEquals(origin.west(), landing.orElseThrow());
    }

    @Test
    void stopsSearchingWhenTheBottomIsBlocked() {
        BlockPos origin = new BlockPos(0, 0, 0);
        assertTrue(VoidProtection.findLanding(origin, pos -> pos.getX() > 3 || pos.getY() != 0, pos -> true).isEmpty());
    }
}
