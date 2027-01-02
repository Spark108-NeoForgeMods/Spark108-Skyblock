package ru.spark108.skyblock.protection;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.world.level.border.BorderStatus;
import net.minecraft.world.level.border.WorldBorder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import ru.spark108.skyblock.config.common.BorderConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.world.IslandPos;

import static org.junit.jupiter.api.Assertions.*;

@Isolated
class WorldLimitsTest {
    private final int originalSpawn = BorderConfig.spawnRadius;
    private final int originalWarning = BorderConfig.warningDistance;

    @AfterEach
    void restoreConfig() {
        BorderConfig.spawnRadius = originalSpawn;
        BorderConfig.warningDistance = originalWarning;
    }

    @Test
    void vanillaBorderMatchesTheIslandIncludingOnlyTheLowerEdge() {
        var border = new WorldBorder();
        var bounds = new IslandBounds(-25, 120, 1000);
        assertTrue(WorldLimits.apply(border, bounds, 1));
        assertEquals(-25, border.getCenterX());
        assertEquals(120, border.getCenterZ());
        assertEquals(2000, border.getSize());
        assertTrue(border.isWithinBounds(-1025, -880));
        assertTrue(border.isWithinBounds(974, 1119));
        assertFalse(border.isWithinBounds(-1026, 120));
        assertFalse(border.isWithinBounds(-25, -881));
        assertFalse(border.isWithinBounds(975, 120));
        assertFalse(border.isWithinBounds(-25, 1120));
        assertFalse(WorldLimits.apply(border, bounds, 1));
    }

    @Test
    void netherScalesTheStoredCenterButKeepsTheLocalDiameter() {
        var border = netherBorder();
        var bounds = new IslandBounds(-17, 49, 128);
        assertTrue(WorldLimits.apply(border, bounds, 8));
        assertEquals(-17, border.getCenterX());
        assertEquals(49, border.getCenterZ());
        assertEquals(256, border.getSize());
        assertEquals(-145, border.getMinX());
        assertEquals(177, border.getMaxZ());
        assertFalse(WorldLimits.apply(border, bounds, 8));

        assertTrue(WorldLimits.apply(border, new IslandBounds(-17, -11, 128), 8));
        assertEquals(-11, border.getCenterZ());
        assertEquals(117, border.getMaxZ());
    }

    @Test
    void resizeAndWarningChangesApplyImmediatelyAndStopVanillaInterpolation() {
        var border = new WorldBorder();
        var bounds = new IslandBounds(0, 0, 128);
        WorldLimits.apply(border, new IslandBounds(0, 0, 1000), 1);
        assertTrue(WorldLimits.apply(border, bounds, 1));
        assertEquals(256, border.getSize());
        assertFalse(border.isWithinBounds(129, 0));
        border.lerpSizeBetween(256, 2000, 60_000);
        assertTrue(WorldLimits.apply(border, bounds, 1));
        assertEquals(BorderStatus.STATIONARY, border.getStatus());
        assertEquals(0, border.getLerpRemainingTime());
        assertEquals(256, border.getSize());
        BorderConfig.warningDistance = 21;
        assertTrue(WorldLimits.apply(border, bounds, 1));
        assertEquals(21, border.getWarningBlocks());
        assertFalse(WorldLimits.apply(border, bounds, 1));
    }

    @Test
    void spawnAndIslandWallsUseIndependentRadiiRegardlessOfPersonalAccess() {
        var data = SkyblockSavedData.load(new CompoundTag(), true);
        var spawn = new Team(data, IslandPos.CENTERED, SkyblockSavedData.SPAWN_ID);
        var island = new Team(data, IslandPos.CENTERED);
        island.policy().overrideRadius(80);
        assertEquals(1000, BorderConfig.spawnRadius);
        BorderConfig.spawnRadius = 1500;
        assertEquals(1500, WorldLimits.around(spawn).radius());
        assertEquals(1000, WorldLimits.around(island).radius());
        assertEquals(80, IslandAccess.bounds(island).radius());
    }

    @Test
    void clientReceivesTheNetherWallAtTheSameDistanceAsTheServer() {
        var bounds = new IslandBounds(43, -21, 1000);
        var server = netherBorder();
        WorldLimits.apply(server, bounds, 8);
        var packet = WorldLimits.packet(bounds, 8, 25000);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ClientboundInitializeBorderPacket.STREAM_CODEC.encode(buf, packet);
            var received = ClientboundInitializeBorderPacket.STREAM_CODEC.decode(buf);
            assertFalse(buf.isReadable());
            assertEquals(0, received.getLerpTime());
            assertEquals(25000, received.getNewAbsoluteMaxSize());
            assertEquals(BorderConfig.warningDistance, received.getWarningBlocks());
            var client = netherBorder();
            client.setCenter(received.getNewCenterX(), received.getNewCenterZ());
            client.setSize(received.getNewSize());
            client.setAbsoluteMaxSize(received.getNewAbsoluteMaxSize());
            assertEquals(server.getMinX(), client.getMinX());
            assertEquals(server.getMaxZ(), client.getMaxZ());
            assertEquals(1000, client.getDistanceToBorder(43, -21));
            assertEquals(1, client.getDistanceToBorder(1042, -21));
            assertEquals(0, client.getDistanceToBorder(43, -1021));
        } finally {
            buf.release();
        }
    }

    // Level exposes dimension-local center coordinates on both the server and client.
    private static WorldBorder netherBorder() {
        return new WorldBorder() {
            @Override public double getCenterX() { return super.getCenterX() / 8.0; }
            @Override public double getCenterZ() { return super.getCenterZ() / 8.0; }
        };
    }
}
