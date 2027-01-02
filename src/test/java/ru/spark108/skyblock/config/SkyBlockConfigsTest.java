package ru.spark108.skyblock.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
}
