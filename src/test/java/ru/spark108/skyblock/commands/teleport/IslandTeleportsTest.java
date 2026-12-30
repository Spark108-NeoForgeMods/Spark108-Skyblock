package ru.spark108.skyblock.commands.teleport;

import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.util.RandomUtility;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IslandTeleportsTest {
    @Test
    void allRoutesShareTheMostRecentSuccessfulTripIncludingOldSaves() {
        var meta = new SkyMeta(null, UUID.randomUUID());
        assertEquals(0, IslandTeleports.deadline(meta.lastTeleport(), 60));
        meta.setLastTeleport(SkyMeta.TeleportType.HOME, 111);
        meta.setLastTeleport(SkyMeta.TeleportType.VISIT, 223);
        meta.setLastTeleport(SkyMeta.TeleportType.SPAWN, 200);
        assertEquals(283, IslandTeleports.deadline(meta.lastTeleport(), 60));
        assertEquals(0, IslandTeleports.deadline(meta.lastTeleport(), 0));
        assertEquals(223, SkyMeta.get(null, meta.save()).lastTeleport());
    }

    @Test
    void roundsRemainingSecondsUpToTheLastTick() {
        assertEquals("0:01", RandomUtility.formattedCooldown(1));
        assertEquals("0:01", RandomUtility.formattedCooldown(20));
        assertEquals("0:02", RandomUtility.formattedCooldown(21));
        assertEquals("1:00", RandomUtility.formattedCooldown(1199));
    }
}
