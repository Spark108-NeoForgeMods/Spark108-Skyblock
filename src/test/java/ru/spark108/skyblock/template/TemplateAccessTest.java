package ru.spark108.skyblock.template;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TemplateAccessTest {
    private static final List<String> TEMPLATES = List.of("default", "platform", "Villa");

    @Test
    void withoutLuckPermsOrForAnAdministratorTheWholeCatalogIsAvailable() {
        var noPlugin = TemplateAccess.rules(false, false, node -> fail("Absent permission service"));
        var admin = TemplateAccess.rules(true, true, node -> fail("Administrator bypass"));
        assertEquals(TEMPLATES, TEMPLATES.stream().filter(noPlugin).toList());
        assertEquals(TEMPLATES, TEMPLATES.stream().filter(admin).toList());
    }

    @Test
    void neitherTheWorldDefaultNorTheFirstTemplateIsImplicitlyFree() {
        var rules = TemplateAccess.rules(true, false, node -> false);
        List<String> allowed = TEMPLATES.stream().filter(rules).toList();
        assertTrue(allowed.isEmpty());
        assertNull(TemplateAccess.selectName(allowed, "default"));
    }

    @Test
    void effectivePermissionsAreCheckedAgainAfterPreviewAndUseLowercaseKeys() {
        Set<String> grants = new HashSet<>(Set.of("ru.spark108.skyblock.template.platform",
                "ru.spark108.skyblock.template.villa"));
        var rules = TemplateAccess.rules(true, false, grants::contains);
        assertEquals(List.of("platform", "Villa"), TEMPLATES.stream().filter(rules).toList());
        assertTrue(rules.test("VILLA"));
        grants.remove("ru.spark108.skyblock.template.villa");
        assertFalse(rules.test("Villa"));
        assertEquals(List.of("platform"), TEMPLATES.stream().filter(rules).toList());
    }

    @Test
    void commandChoosesAllowedWorldTemplateOrFirstInConfigurationOrder() {
        var allowed = List.of("platform", "Villa");
        assertEquals("Villa", TemplateAccess.selectName(allowed, "Villa"));
        assertEquals("platform", TemplateAccess.selectName(allowed, "default"));
        assertEquals("platform", TemplateAccess.selectName(allowed, "removed"));
    }
}
