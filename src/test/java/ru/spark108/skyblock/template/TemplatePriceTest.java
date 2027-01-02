package ru.spark108.skyblock.template;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.config.mapper.TemplateInfoMapper;

import static org.junit.jupiter.api.Assertions.*;

class TemplatePriceTest {
    private final TemplateInfoMapper mapper = new TemplateInfoMapper();

    @Test
    void legacyTemplatesStayFreeWithoutAConfiguredPermission() {
        var json = JsonParser.parseString("""
            {"name":"default","file":"default.nbt","spawns":"default"}
            """).getAsJsonObject();
        TemplateInfo info = mapper.fromJson(json);
        assertEquals(0, info.price());
        assertEquals("auto", info.currency());
        assertFalse(mapper.toJson(info).has("permission"));
    }

    @Test
    void priceAndHintSurviveConfigurationRewrite() {
        var json = JsonParser.parseString("""
            {"name":"diamond_platform","file":"diamond_platform.nbt","spawns":"default",
             "price":1000,"currency":"coins","permissionDescription":"VIP"}
            """).getAsJsonObject();
        var saved = mapper.toJson(mapper.fromJson(json));
        assertEquals(1000, saved.get("price").getAsDouble());
        assertEquals("coins", saved.get("currency").getAsString());
        assertEquals("VIP", saved.get("permissionDescription").getAsString());
        assertFalse(saved.has("permission"));
        json.addProperty("price", -1);
        assertThrows(IllegalArgumentException.class, () -> mapper.fromJson(json));
    }
}
