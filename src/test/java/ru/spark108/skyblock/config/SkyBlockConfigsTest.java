package ru.spark108.skyblock.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.spark108.core.ConfigManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SkyBlockConfigsTest {
    @TempDir Path directory;

    @Test
    void importsJson5OnceWithoutChangingTheOriginal() throws IOException {
        String old = """
                {
                  // Стоимость острова
                  "templateList": [{"name": "Алмазная платформа", "price": 1000, "currency": "coins"}],
                  "mainSpawnIsland": null
                }
                """;
        Path legacy = Files.writeString(directory.resolve("old.json5"), old);
        Path current = directory.resolve("templates.json5");
        SkyBlockConfigs.importLegacy(legacy, current);
        assertEquals(old, Files.readString(current));
        String edited = old.replace("1000", "1250");
        Files.writeString(current, edited);
        SkyBlockConfigs.importLegacy(legacy, current);
        assertEquals(edited, Files.readString(current));
        assertEquals(old, Files.readString(legacy));
    }

    @Test
    void absentOrInvalidSourceNeverCreatesABrokenTarget() throws IOException {
        Path legacy = directory.resolve("old.json5");
        Path current = directory.resolve("world.json5");
        SkyBlockConfigs.importLegacy(legacy, current);
        assertTrue(Files.notExists(current));
        Files.writeString(legacy, "{");
        assertThrows(UncheckedIOException.class, () -> SkyBlockConfigs.importLegacy(legacy, current));
        assertTrue(Files.notExists(current));
        assertEquals("{", Files.readString(legacy));
    }

    @Test
    void zeroLegacyRadiusDoesNotDisableDedicatedSpawnOrApplyDormantRules() throws IOException {
        Path legacy = Files.writeString(directory.resolve("spawn.json5"), """
                {
                  // No protected area in the old shared world.
                  "spawnProtectionRadius": 0,
                  "spawnProtectionEvents": [],
                  "radiusToFindValidSpawn": 50
                }
                """);
        Path current = directory.resolve("spawn_protection.json5");
        SkyBlockConfigs.importSpawnProtection(legacy, current);
        var migrated = ConfigManager.parseJson5(Files.readString(current));
        assertEquals(ConfigManager.parseJson5("{\"sharedRadiusInChunks\": 0}"), migrated);
    }

    @Test
    void importsSpawnInteractionListsAndOnlySelectedLegacyEvents() throws IOException {
        String old = """
                {
                  "spawnProtectionRadius": 4,
                  "spawnProtectionEvents": ["interact_blocks", "MOB_GRIEFING", "mobs_spawn", "healing", "apply_bonemeal"],
                  "interactionBlocksInSpawnProtection": {"allow_list": true, "elements": ["minecraft:lever", "mod:*"]},
                  "interactionItemsInSpawnProtection": {"allow_list": false, "elements": ["minecraft:bucket"]},
                  "interactionEntitiesInSpawnProtection": {"allow_list": true, "elements": [
                    "minecraft:villager", {"allow": false, "regex": "other:.*"}
                  ]}
                }
                """;
        Path legacy = Files.writeString(directory.resolve("spawn.json5"), old);
        Path current = directory.resolve("spawn_protection.json5");
        SkyBlockConfigs.importSpawnProtection(legacy, current);
        assertEquals(old, Files.readString(legacy));
        var source = ConfigManager.parseJson5(old);
        var migrated = ConfigManager.parseJson5(Files.readString(current));
        assertEquals(4, migrated.get("sharedRadiusInChunks").getAsInt());
        assertEquals(source.get("interactionBlocksInSpawnProtection"), migrated.get("allowedBlocks"));
        assertEquals(source.get("interactionItemsInSpawnProtection"), migrated.get("allowedItems"));
        assertEquals(source.get("interactionEntitiesInSpawnProtection"), migrated.get("allowedEntities"));
        assertTrue(migrated.get("blockBlockUse").getAsBoolean());
        assertTrue(migrated.get("blockBreaking").getAsBoolean());
        assertTrue(migrated.get("blockPlacement").getAsBoolean());
        assertTrue(migrated.get("blockMobGriefing").getAsBoolean());
        assertTrue(migrated.get("blockNaturalSpawns").getAsBoolean());
        assertTrue(migrated.get("restoreHealth").getAsBoolean());
        assertFalse(migrated.get("blockEntityUse").getAsBoolean());
        assertFalse(migrated.get("blockExplosions").getAsBoolean());
        assertFalse(migrated.get("blockDamage").getAsBoolean());
        assertFalse(migrated.get("blockCropGrowth").getAsBoolean());
        assertTrue(migrated.get("blockBonemeal").getAsBoolean());
    }

    @Test
    void legacyCropGrowthBanDoesNotImplyABonemealBan() throws IOException {
        Path legacy = Files.writeString(directory.resolve("spawn.json5"), """
                {"spawnProtectionRadius": 1, "spawnProtectionEvents": ["crop_grow"]}
                """);
        Path current = directory.resolve("spawn_protection.json5");
        SkyBlockConfigs.importSpawnProtection(legacy, current);
        var migrated = ConfigManager.parseJson5(Files.readString(current));
        assertTrue(migrated.get("blockCropGrowth").getAsBoolean());
        assertFalse(migrated.get("blockBonemeal").getAsBoolean());
        assertFalse(migrated.get("blockBlockUse").getAsBoolean());
        assertFalse(migrated.get("blockBreaking").getAsBoolean());
        assertFalse(migrated.get("blockPlacement").getAsBoolean());
    }

    @Test
    void existingSpawnProtectionFileWinsOverLegacySettings() throws IOException {
        Path legacy = Files.writeString(directory.resolve("spawn.json5"), """
                {"spawnProtectionRadius": 8, "spawnProtectionEvents": ["damage"]}
                """);
        String edited = """
                {
                  // Operator settings
                  "enabled": false,
                  "blockDamage": false,
                  "sharedRadiusInChunks": 1
                }
                """;
        Path current = Files.writeString(directory.resolve("spawn_protection.json5"), edited);
        SkyBlockConfigs.importSpawnProtection(legacy, current);
        assertEquals(edited, Files.readString(current));
    }
}
