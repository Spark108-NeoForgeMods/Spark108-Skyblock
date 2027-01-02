package ru.spark108.skyblock.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Keep the original structures for rollback, without restoring deleted templates on later launches. */
final class TemplateMigration {
    private TemplateMigration() {}

    static void importOnce(Path legacyTemplates, Path templates) throws IOException {
        Path marker = templates.resolve(".legacy-imported");
        if (Files.exists(marker, NOFOLLOW_LINKS) || !Files.isDirectory(legacyTemplates, NOFOLLOW_LINKS)
                || Files.isSymbolicLink(templates)) return;

        Files.createDirectories(templates);
        for (String folder : List.of("islands", "spreads", "portals", "icons")) {
            Path target = templates.resolve(folder);
            // A configured portal takes precedence even if the old one used the other format.
            boolean hasPortal = folder.equals("portals") && (Files.exists(target.resolve("to_nether.nbt"), NOFOLLOW_LINKS)
                    || Files.exists(target.resolve("to_nether.snbt"), NOFOLLOW_LINKS));
            copyDirectory(legacyTemplates.resolve(folder), target, folder.equals("icons"), hasPortal);
        }
        Files.createFile(marker);
    }

    private static void copyDirectory(Path source, Path target, boolean icons, boolean hasPortal) throws IOException {
        if (!Files.isDirectory(source, NOFOLLOW_LINKS) || Files.isSymbolicLink(target)) return;
        try (var entries = Files.newDirectoryStream(source)) {
            for (Path entry : entries) {
                String name = entry.getFileName().toString();
                if (hasPortal && (name.equals("to_nether.nbt") || name.equals("to_nether.snbt"))) continue;
                Path destination = target.resolve(name);
                if (Files.isDirectory(entry, NOFOLLOW_LINKS)) {
                    copyDirectory(entry, destination, icons, false);
                } else if (Files.isRegularFile(entry, NOFOLLOW_LINKS) && !Files.exists(destination, NOFOLLOW_LINKS)
                        && (name.endsWith(".nbt") || name.endsWith(".snbt") || icons && name.endsWith(".png"))) {
                    Files.createDirectories(target);
                    // A failed copy must not leave a partial structure that would win on the next launch.
                    Path temporary = Files.createTempFile(target, ".import-", ".tmp");
                    try {
                        Files.copy(entry, temporary, StandardCopyOption.REPLACE_EXISTING);
                        Files.move(temporary, destination);
                    } finally {
                        Files.deleteIfExists(temporary);
                    }
                }
            }
        }
    }
}
