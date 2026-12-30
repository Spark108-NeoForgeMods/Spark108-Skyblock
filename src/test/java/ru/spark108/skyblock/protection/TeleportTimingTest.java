package ru.spark108.skyblock.protection;

import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.config.common.PermissionsConfig.Teleports;
import ru.spark108.skyblock.data.SkyMeta.TeleportType;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TeleportTimingTest {
    private static final TeleportTiming DEFAULTS = new TeleportTiming(3600, 60);

    @Test
    void defaultsAreThreeMinutesAndThreeSecondsForEveryDestination() {
        for (TeleportType type : TeleportType.values()) assertEquals(DEFAULTS, TeleportTiming.defaults(type));
    }

    @Test
    void explicitGlobalCooldownSupersedesCustomizedLegacyTicks() {
        int originalHome = Teleports.Cooldowns.homeCooldown;
        int originalSeconds = Teleports.cooldownSeconds;
        int originalDelay = Teleports.delaySeconds;
        try {
            Teleports.Cooldowns.homeCooldown = 35;
            assertEquals(new TeleportTiming(35, 60), TeleportTiming.defaults(TeleportType.HOME));
            assertEquals(DEFAULTS, TeleportTiming.defaults(TeleportType.SPAWN));
            Teleports.cooldownSeconds = 0;
            Teleports.delaySeconds = 1;
            for (TeleportType type : TeleportType.values()) {
                assertEquals(new TeleportTiming(0, 20), TeleportTiming.defaults(type));
            }
        } finally {
            Teleports.Cooldowns.homeCooldown = originalHome;
            Teleports.cooldownSeconds = originalSeconds;
            Teleports.delaySeconds = originalDelay;
        }
    }

    @Test
    void overridesAreIndependentAndZeroDisablesEachTimer() {
        assertEquals(new TeleportTiming(0, 60), DEFAULTS.withMeta("0", null));
        assertEquals(new TeleportTiming(3600, 0), DEFAULTS.withMeta(null, "0.0"));
        assertEquals(new TeleportTiming(600, 5), DEFAULTS.withMeta(" 30 ", "0.25"));
        assertEquals(new TeleportTiming(1, 21), DEFAULTS.withMeta("0.001", "1.01"));
    }

    @Test
    void invalidAndOverflowingValuesFallBackIndividually() {
        for (String invalid : new String[]{null, "", "-1", "3,5", "NaN", "1e9", "107374182.36", "9".repeat(100)}) {
            assertEquals(new TeleportTiming(3600, 20), DEFAULTS.withMeta(invalid, "1"));
            assertEquals(new TeleportTiming(20, 60), DEFAULTS.withMeta("1", invalid));
        }
        assertEquals(new TeleportTiming(Integer.MAX_VALUE, 60), DEFAULTS.withMeta("107374182.35", null));
    }
}
