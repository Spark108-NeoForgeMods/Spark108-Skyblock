package ru.spark108.skyblock.util;

import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TemplateFileTest {
    @Test
    void alternateFormatDoesNotReuseAnIslandId(@TempDir Path temp) throws Exception {
        Files.createFile(temp.resolve("villa.nbt"));
        Files.createFile(temp.resolve("villa_1.snbt"));
        Path next = RandomUtility.getFilePath(temp, "villa", "snbt", "Villa"::equalsIgnoreCase);
        assertEquals(temp.resolve("villa_2.snbt"), next);
    }

    @Test
    void savedStructuresCanBeReadDirectlyInBothFormats(@TempDir Path temp) throws Exception {
        var directory = Files.createDirectories(temp.resolve("spark108/skyblock/templates/islands"));
        try (var input = getClass().getResourceAsStream("/spark108_skyblock-template.nbt")) {
            assertNotNull(input);
            var original = NbtIo.readCompressed(input, NbtAccounter.unlimitedHeap());
            for (String extension : new String[]{"nbt", "snbt"}) {
                Path file = directory.resolve("island." + extension);
                TemplateUtil.writeTemplate(file, original.copy(), extension.equals("snbt"));
                var saved = TemplateUtil.readTemplate(file);
                assertEquals(NbtUtils.structureToSnbt(original.copy()), NbtUtils.structureToSnbt(saved));
                Files.delete(file);
            }
        }
    }
}
