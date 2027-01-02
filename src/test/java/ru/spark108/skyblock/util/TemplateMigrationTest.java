package ru.spark108.skyblock.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.abort;

class TemplateMigrationTest {
    @TempDir Path config;
    private Path legacy;
    private Path templates;

    @BeforeEach
    void paths() {
        legacy = config.resolve("spark108_skyblock/templates");
        templates = config.resolve("spark108/skyblock/templates");
    }

    private static Path write(Path directory, String relative, String contents) throws IOException {
        Path file = directory.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, contents);
    }

    @Test
    void missingLegacyDirectoryLeavesExistingTemplatesAlone() throws IOException {
        Path island = write(templates, "islands/default.nbt", "current");
        TemplateMigration.importOnce(legacy, templates);
        assertEquals("current", Files.readString(island));
        assertTrue(Files.notExists(legacy));
    }

    @Test
    void importsStructuresAndPreviewFilesWithTheirRelativePathsAndPreservesOriginals() throws IOException {
        var files = List.of("islands/default.nbt", "islands/custom/villa.snbt",
                "spreads/chest.nbt", "spreads/nether/lava.snbt",
                "portals/to_nether.nbt", "portals/custom/return.snbt",
                "icons/default.png", "icons/custom/villa.nbt", "icons/custom/return.snbt");
        for (String file : files) write(legacy, file, file);
        byte[] binary = {(byte) 0x89, 0x50, 0x4e, 0x47, 0, (byte) 0xff};
        Files.write(legacy.resolve("icons/default.png"), binary);

        TemplateMigration.importOnce(legacy, templates);

        for (String file : files) {
            assertEquals(-1L, Files.mismatch(legacy.resolve(file), templates.resolve(file)), file);
        }
        assertArrayEquals(binary, Files.readAllBytes(templates.resolve("icons/default.png")));
    }

    @Test
    void destinationWinsConflictsAndDeletingAnImportedFileIsPermanent() throws IOException {
        Path old = write(legacy, "islands/villa.nbt", "old");
        Path current = write(templates, "islands/villa.nbt", "updated");
        Path originalIcon = write(legacy, "icons/villa.png", "old icon");
        Path importedIcon = templates.resolve("icons/villa.png");

        TemplateMigration.importOnce(legacy, templates);
        assertEquals("updated", Files.readString(current));
        assertEquals("old", Files.readString(old));
        assertEquals("old icon", Files.readString(importedIcon));
        Files.delete(importedIcon);
        write(legacy, "islands/later.nbt", "added after migration");

        TemplateMigration.importOnce(legacy, templates);
        assertTrue(Files.notExists(importedIcon));
        assertTrue(Files.notExists(templates.resolve("islands/later.nbt")));
        assertEquals("old icon", Files.readString(originalIcon));
        assertEquals("updated", Files.readString(current));
    }

    @Test
    void migratedBinaryPortalDoesNotHideTheCurrentTextPortal() throws IOException {
        Path legacyPortal = write(legacy, "portals/to_nether.nbt", "old");
        Path portal = write(templates, "portals/to_nether.snbt", "current");
        write(legacy, "portals/other.nbt", "other");

        TemplateMigration.importOnce(legacy, templates);

        assertTrue(Files.notExists(templates.resolve("portals/to_nether.nbt")));
        assertEquals("old", Files.readString(legacyPortal));
        assertEquals("current", Files.readString(portal));
        assertEquals("other", Files.readString(templates.resolve("portals/other.nbt")));
    }

    @Test
    void aFailedImportCanResumeWithoutOverwritingAnythingAlreadyPresent() throws IOException {
        write(legacy, "islands/villa.nbt", "legacy");
        write(legacy, "spreads/chest.nbt", "missing");
        Path current = write(templates, "islands/villa.nbt", "current");
        Path blocker = write(templates, "spreads", "not a directory");

        assertThrows(IOException.class, () -> TemplateMigration.importOnce(legacy, templates));
        assertEquals("not a directory", Files.readString(blocker));
        Files.delete(blocker);
        TemplateMigration.importOnce(legacy, templates);

        assertEquals("missing", Files.readString(templates.resolve("spreads/chest.nbt")));
        assertEquals("current", Files.readString(current));
    }

    @Test
    void ignoresUnrelatedDirectoriesBackupsAndImagesOutsideIcons() throws IOException {
        var ignored = List.of("loose.nbt", "other/islands/default.nbt", "islands/default.nbt.old",
                "spreads/subfolder/note.txt", "portals/information.txt", "icons/old.zip",
                "islands/custom/villa.png", "spreads/image.png", "portals/icon.png");
        for (String file : ignored) write(legacy, file, file);

        TemplateMigration.importOnce(legacy, templates);

        for (String file : ignored) {
            assertTrue(Files.notExists(templates.resolve(file)), file);
            assertEquals(file, Files.readString(legacy.resolve(file)));
        }
    }

    @Test
    void skipsSymbolicLinksToFilesAndDirectoriesWhileKeepingRegularSiblings() throws IOException {
        Path other = write(config, "outside/other.nbt", "unrelated");
        write(legacy, "islands/real.nbt", "regular");
        write(legacy, "spreads/chest.nbt", "not for outside");
        Files.createDirectories(templates);
        try {
            Files.createSymbolicLink(legacy.resolve("islands/link.nbt"), other);
            Files.createSymbolicLink(legacy.resolve("islands/nested"), other.getParent());
            Files.createSymbolicLink(templates.resolve("spreads"), other.getParent());
        } catch (UnsupportedOperationException | FileSystemException unsupported) {
            abort("Symbolic links unavailable in the test directory: " + unsupported.getMessage());
        }

        TemplateMigration.importOnce(legacy, templates);

        assertEquals("regular", Files.readString(templates.resolve("islands/real.nbt")));
        assertTrue(Files.notExists(templates.resolve("islands/link.nbt"), LinkOption.NOFOLLOW_LINKS));
        assertTrue(Files.notExists(templates.resolve("islands/nested"), LinkOption.NOFOLLOW_LINKS));
        assertTrue(Files.notExists(other.resolveSibling("chest.nbt")));
        assertEquals("unrelated", Files.readString(other));
    }
}
