package ru.spark108.skyblock.template;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PortalTemplateTest {
    @Test
    void canonicalPortalWinsOverEarlierBackupNamesInEitherFormat() {
        for (String extension : new String[]{"nbt", "snbt"}) {
            File portal = new File("to_nether." + extension);
            var choice = Stream.of(new File("to_nether-backup.nbt"), new File("to_nether.bak.nbt"),
                    new File("to_nether_1.nbt"), portal).min(TemplateLoader.PORTAL_ORDER);
            assertEquals(portal, choice.orElseThrow());
        }
    }
}
