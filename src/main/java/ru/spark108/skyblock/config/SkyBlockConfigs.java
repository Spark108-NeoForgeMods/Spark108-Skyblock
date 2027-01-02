package ru.spark108.skyblock.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.moddingx.libx.config.ConfigManager;
import org.moddingx.libx.config.mapper.ValueMapper;
import org.moddingx.libx.impl.config.ConfigKey;
import org.moddingx.libx.impl.config.ModMappers;
import ru.spark108.core.ConfigurationSection;
import ru.spark108.skyblock.compat.CadmusCompat;
import ru.spark108.skyblock.compat.heracles.HeraclesCompat;
import ru.spark108.skyblock.config.common.*;
import ru.spark108.skyblock.config.mapper.*;
import ru.spark108.skyblock.gui.config.SimpleDateFormatMapper;
import ru.spark108.skyblock.util.SkyPaths;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Core and LibX share one file per section. LibX supplies the existing typed fields and network codecs. */
public final class SkyBlockConfigs {
    private static final String ROOT = ConfigurationSection.DEFAULT_ROOT;
    private static final String MOD = "skyblock";

    private SkyBlockConfigs() {}

    public static void register() {
        // The file namespace comes from Core, not the active NeoForge mod container.
        ModMappers mappers = ModMappers.get(ROOT);
        mappers.registerValueMapper(new BlockMapper());
        mappers.registerValueMapper(new BlockPosMapper());
        mappers.registerValueMapper(new FlatLayersMapper());
        mappers.registerValueMapper(new ResourceKeyMapper());
        mappers.registerValueMapper(new SpawnsProviderMapper());
        mappers.registerValueMapper(new SpreadsProviderMapper());
        mappers.registerValueMapper(new SurroundingBlocksProviderMapper());
        mappers.registerValueMapper(new TemplateInfoMapper());
        mappers.registerValueMapper(new TemplateSpawnsMapper());
        mappers.registerValueMapper(new TemplateSpreadsMapper());
        mappers.registerValueMapper(new TemplateSurroundingBlocksMapper());

        if (FMLEnvironment.dist == Dist.CLIENT) {
            mappers.registerValueMapper(new SimpleDateFormatMapper());
            register("client", "Настройки клиента", ClientConfig.class, true);
            register("gui", "Формат дат в интерфейсе", ru.spark108.skyblock.gui.config.ClientConfig.class, true);
        }

        register("borders", "Границы и покупка расширений", BorderConfig.class);
        register("customization", "Настройки островов", CustomizationConfig.class);
        register("dimensions", "Измерения", DimensionsConfig.class);
        register("inventory", "Инвентарь", InventoryConfig.class);
        register("island_levels", "Уровень острова и стоимость блоков", IslandLevelConfig.class);
        register("permissions", "Права и телепортация", PermissionsConfig.class);
        register("protection", "Защита острова", ProtectionConfig.class);
        Path spawn = SkyPaths.CORE_CONFIG.resolve("spawn.json5");
        importLegacy(SkyPaths.MOD_CONFIG.resolve("spawn.json5"), spawn);
        importSpawnProtection(spawn, SkyPaths.CORE_CONFIG.resolve("spawn_protection.json5"));
        register("spawn_protection", "Защита спауна", SpawnProtectionConfig.class);
        register("spawn", "Точки появления", SpawnConfig.class);
        register("structures", "Генерация структур", StructuresConfig.class);
        register("templates", "Шаблоны и цены островов", TemplatesConfig.class);
        register("world", "Генерация миров", WorldConfig.class);
        if (ModList.get().isLoaded(CadmusCompat.MODID)) {
            register("compatability/" + CadmusCompat.MODID, "Интеграция с Cadmus", CadmusConfig.class);
        }
        if (ModList.get().isLoaded(HeraclesCompat.MODID)) {
            register("compatability/" + HeraclesCompat.MODID, "Интеграция с Heracles", HeraclesConfig.class);
        }

        ConfigurationSection starter = section("starter_inventory", "Стартовые предметы")
                .add("items", new JsonArray(), "Предметы", "Список записей с полем Item и необязательным полем Slot.")
                .add("curios_items", new JsonArray(), "Аксессуары", "Предметы для слотов Curios.");
        starter.addChangeListener(changed -> {
            var server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) {
                server.execute(() -> StartingInventory.loadStarterItems(server.registryAccess()));
            }
        });
        ru.spark108.core.ConfigManager.register(starter);
    }

    public static ConfigurationSection templates() {
        return ru.spark108.core.ConfigManager.get(MOD, "templates");
    }

    static ConfigurationSection starterInventory() {
        return ru.spark108.core.ConfigManager.get(MOD, "starter_inventory");
    }

    private static ConfigurationSection section(String legacyName, String title) {
        String name = legacyName.substring(legacyName.lastIndexOf('/') + 1);
        importLegacy(SkyPaths.MOD_CONFIG.resolve(legacyName + ".json5"), SkyPaths.CORE_CONFIG.resolve(name + ".json5"));
        return new ConfigurationSection(MOD, name).describe("SkyBlock", title);
    }

    static void importLegacy(Path source, Path target) {
        if (Files.notExists(target) && Files.isRegularFile(source)) {
            try {
                ru.spark108.core.ConfigManager.parseJson5(Files.readString(source));
                Files.copy(source, target);
            } catch (IOException failure) {
                throw new UncheckedIOException("Cannot import SkyBlock configuration " + source, failure);
            }
        }
    }

    // Take the old settings once, before the point and height settings are registered separately.
    static void importSpawnProtection(Path spawn, Path target) {
        if (Files.exists(target) || !Files.isRegularFile(spawn)) return;
        try {
            JsonObject old = ru.spark108.core.ConfigManager.parseJson5(Files.readString(spawn));
            JsonObject settings = new JsonObject();
            for (String kind : List.of("Blocks", "Items", "Entities")) {
                JsonElement list = old.get("interaction" + kind + "InSpawnProtection");
                if (list != null && list.isJsonObject()) settings.add("allowed" + kind, list);
            }
            JsonElement radius = old.get("spawnProtectionRadius");
            if (radius != null && radius.isJsonPrimitive() && radius.getAsJsonPrimitive().isNumber()) {
                settings.addProperty("sharedRadiusInChunks", Math.max(0, radius.getAsInt()));
                // A zero radius meant the legacy rules were dormant. It must not turn off the dedicated hub.
                if (radius.getAsInt() > 0 && old.get("spawnProtectionEvents") instanceof JsonArray events) {
                    var enabled = new HashSet<String>();
                    events.forEach(event -> enabled.add(event.getAsString().toLowerCase(Locale.ROOT)));
                    settings.addProperty("blockBlockUse", enabled.contains("interact_blocks"));
                    settings.addProperty("blockBreaking", enabled.contains("interact_blocks"));
                    settings.addProperty("blockPlacement", enabled.contains("interact_blocks"));
                    settings.addProperty("blockEntityUse", enabled.contains("interact_entities"));
                    settings.addProperty("blockMobGriefing", enabled.contains("mob_griefing"));
                    settings.addProperty("blockExplosions", enabled.contains("explosions"));
                    settings.addProperty("blockCropGrowth", enabled.contains("crop_grow"));
                    settings.addProperty("blockBonemeal", enabled.contains("apply_bonemeal"));
                    settings.addProperty("blockNaturalSpawns", enabled.contains("mobs_spawn"));
                    settings.addProperty("blockDamage", enabled.contains("damage"));
                    settings.addProperty("restoreHealth", enabled.contains("healing"));
                }
            }
            if (!settings.isEmpty()) Files.writeString(target, settings.toString(), StandardOpenOption.CREATE_NEW);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot migrate spawn protection from " + spawn, failure);
        }
    }

    private static void register(String legacyName, String title, Class<?> type) {
        register(legacyName, title, type, false);
    }

    private static void register(String legacyName, String title, Class<?> type, boolean clientOnly) {
        ConfigurationSection section = section(legacyName, title).gsonCompatible();
        // Capture the declared defaults before LibX loads the administrator's values.
        Map<String, JsonObject> groups = new LinkedHashMap<>();
        declare(section, groups, type, type);
        groups.forEach(section::add);
        ru.spark108.core.ConfigManager.register(section);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ROOT, MOD + "/" + section.getFileName());
        ConfigManager.registerConfig(id, type, clientOnly);
        section.addChangeListener(changed -> {
            var server = ServerLifecycleHooks.getCurrentServer();
            if (clientOnly || server == null) {
                ConfigManager.reloadConfig(type);
            } else {
                server.execute(() -> {
                    ConfigManager.reloadConfig(type);
                    ConfigManager.synchronize(server, type);
                });
            }
        });
    }

    private static void declare(ConfigurationSection section, Map<String, JsonObject> groups, Class<?> root, Class<?> type) {
        for (Field field : type.getDeclaredFields()) {
            ConfigKey key = ConfigKey.create(ROOT, field, root);
            if (key == null) continue;
            Object value;
            try {
                value = field.get(null);
            } catch (IllegalAccessException failure) {
                throw new IllegalStateException("Cannot read configuration field " + field, failure);
            }
            JsonElement json = encode(key.mapper, value);
            if (key.path.size() == 1) {
                Object initial = value instanceof Number || value instanceof Boolean ? value : json;
                section.add(key.path.getFirst(), initial, null, String.join("\n", key.comment));
            } else {
                JsonObject group = groups.computeIfAbsent(key.path.getFirst(), name -> new JsonObject());
                for (int i = 1; i < key.path.size() - 1; i++) {
                    String name = key.path.get(i);
                    if (!group.has(name)) group.add(name, new JsonObject());
                    group = group.getAsJsonObject(name);
                }
                group.add(key.path.getLast(), json);
            }
        }
        for (Class<?> nested : type.getDeclaredClasses()) {
            declare(section, groups, root, nested);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> JsonElement encode(ValueMapper<T, ?> mapper, Object value) {
        return mapper.toJson((T) value);
    }
}
