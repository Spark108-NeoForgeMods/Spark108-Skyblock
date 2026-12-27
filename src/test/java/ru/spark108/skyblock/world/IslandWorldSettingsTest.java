package ru.spark108.skyblock.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IslandWorldSettingsTest {
    @Test
    void localSkyUsesThePhysicalDayEvenAtMidnightAndRollover() {
        for (int hour : new int[]{0, 1000, 6000, 13000, 18000, 23999}) {
            var settings = new IslandWorldSettings(hour, "reset", null);
            for (long physical : new long[]{0, 1, 23999, 24000, 24001, 24000L * 900000 + 17999}) {
                assertEquals(physical / 24000, settings.skyTime(physical) / 24000);
                assertEquals(hour, settings.skyTime(physical) % 24000);
                assertEquals(physical, IslandWorldSettings.DEFAULT.skyTime(physical));
            }
        }
    }

    @Test
    void presetsMatchMinecraftAndNegativeInputCannotResetTheClock() {
        assertEquals(1000, WorldCommands.parseTime("day"));
        assertEquals(6000, WorldCommands.parseTime("noon"));
        assertEquals(13000, WorldCommands.parseTime("night"));
        assertEquals(18000, WorldCommands.parseTime("midnight"));
        assertEquals(0, WorldCommands.parseTime("0"));
        assertEquals(23999, WorldCommands.parseTime("23999"));
        assertEquals(-1, WorldCommands.parseTime("reset"));
        for (String invalid : new String[]{"-1", "24000", "10000000000", "", "soon"}) {
            assertTrue(WorldCommands.parseTime(invalid) < -1);
        }
    }

    @Test
    void biomeAndWeatherSurviveSavingWithoutStoringTheClock() {
        for (String weather : IslandWorldSettings.WEATHER) {
            var settings = new IslandWorldSettings(0, weather, ResourceLocation.parse("example:blue_hills"));
            assertEquals(settings, IslandWorldSettings.load(settings.save()));
        }
        assertTrue(IslandWorldSettings.DEFAULT.save().isEmpty());
        assertEquals(IslandWorldSettings.DEFAULT, IslandWorldSettings.load(new CompoundTag()));
    }

    @Test
    void invalidSavedOverridesFallBackIndependently() {
        var tag = new CompoundTag();
        tag.putInt("time", 24000);
        tag.putString("weather", "rain");
        tag.putString("biome", "not a valid biome");
        assertEquals(new IslandWorldSettings(-1, "rain", null), IslandWorldSettings.load(tag));
        tag.putInt("time", 8000);
        tag.putString("weather", "unknown");
        assertEquals(new IslandWorldSettings(8000, "reset", null), IslandWorldSettings.load(tag));
    }
}
