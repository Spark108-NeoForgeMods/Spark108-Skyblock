package ru.spark108.skyblock.template;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.protection.TemplatePurchase;
import ru.spark108.skyblock.config.values.providers.SpawnsProvider;
import ru.spark108.skyblock.config.values.providers.SpreadsProvider;
import ru.spark108.skyblock.config.values.providers.SurroundingBlocksProvider;
import ru.spark108.skyblock.util.SkyPaths;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.util.*;

public class TemplateLoader {

    private static final List<String> TEMPLATE_NAMES = new ArrayList<>();
    private static final Map<String, String> PERMISSION_HINTS = new HashMap<>();
    private static final Map<String, TemplateInfo> PAID_TEMPLATES = new HashMap<>();
    // Keep the client view separate from the integrated server's registry.
    private static TemplateCatalog clientCatalog = TemplateCatalog.EMPTY;
    private static int clientRevision;
    private static final Map<String, ConfiguredTemplate> TEMPLATE_MAP = new HashMap<>();
    private static ConfiguredTemplate TEMPLATE;
    private static Optional<Integer> PALETTE_INDEX = Optional.empty();
    private static NetherPortalTemplate NETHER_PORTAL;

    public static void updateTemplates() {
        try {
            TEMPLATE_NAMES.clear();
            PERMISSION_HINTS.clear();
            PAID_TEMPLATES.clear();
            TEMPLATE_MAP.clear();
            NETHER_PORTAL = null;
            SkyPaths.copyTemplateFile();
            Set<String> takenNames = new HashSet<>();

            for (TemplateInfo info : TemplatesConfig.templateList) {
                if (info.spawns() instanceof SpawnsProvider.Reference(String name) && !TemplatesConfig.spawnPointReferences.containsKey(name)) {
                    throw new IllegalArgumentException("Spawns configuration \"" + info.spawns() + "\" is not defined: " + info.name());
                }

                if (info.spawns().templateSpawns().allEmpty()) {
                    throw new IllegalArgumentException("Spawns configuration \"" + info.spawns() + "\" is empty: " + info.name());
                }

                if (info.surroundingBlocks() instanceof SurroundingBlocksProvider.Reference(String name) && !TemplatesConfig.surroundingBlockReferences.containsKey(name)) {
                    throw new IllegalArgumentException("Surrounding blocks configuration \"" + info.surroundingBlocks() + "\" is not defined: " + info.name());
                }

                if (info.spreads() instanceof SpreadsProvider.Reference(String name) && !TemplatesConfig.spreadReferences.containsKey(name)) {
                    throw new IllegalArgumentException("Spreads configuration \"" + info.spreads() + "\" is not defined: " + info.name());
                }

                if (!SkyPaths.ISLANDS_DIR.resolve(info.file()).toFile().exists()) {
                    throw new IllegalArgumentException("Template file \"" + info.file() + "\" does not exist: " + info.name());
                }

                if (takenNames.contains(info.name().toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("Template name \"" + info.name() + "\" is defined too many times.");
                }

                takenNames.add(info.name().toLowerCase(Locale.ROOT));
                ConfiguredTemplate template = new ConfiguredTemplate(info);
                TEMPLATE_NAMES.add(info.name());
                if (info.price() > 0) PAID_TEMPLATES.put(info.name(), info);
                if (!info.permissionDescription().isBlank()) PERMISSION_HINTS.put(info.name(), info.permissionDescription());
                TEMPLATE_MAP.put(info.name().toLowerCase(Locale.ROOT), template);
                SkyBlock.getLogger().info("Loaded template \"{}\" from \"{}\".", info.name(), info.file());
            }

            if (TEMPLATE_MAP.isEmpty()) {
                throw new IllegalStateException("You need at least one configured template.");
            }

            ConfiguredTemplate current = TEMPLATE == null ? null : getConfiguredTemplate(TEMPLATE.getName());
            if (current == null) {
                setTemplate(TEMPLATE_MAP.get(TEMPLATE_NAMES.getFirst().toLowerCase(Locale.ROOT)));
            } else if (PALETTE_INDEX.isPresent() && validPalette(current, PALETTE_INDEX.get())) {
                TEMPLATE = current.onlyWithPalette(PALETTE_INDEX.get());
            } else {
                setTemplate(current);
            }

            //noinspection DataFlowIssue
            Optional<File> netherPortalFile = Arrays.stream(SkyPaths.PORTALS_DIR.toFile().listFiles())
                    .filter(SkyPaths.NBT_OR_SNBT)
                    .filter(file -> file.getName().startsWith("to_nether"))
                    .min(PORTAL_ORDER);
            netherPortalFile.ifPresent(file -> NETHER_PORTAL = new NetherPortalTemplate(file));
        } catch (IOException e) {
            throw new RuntimeException("Cannot load templates.", e);
        }
    }

    // Older packs may only have a suffixed filename. Never prefer it to a configured portal.
    static final Comparator<File> PORTAL_ORDER = Comparator.comparingInt((File file) -> switch (file.getName()) {
        case "to_nether.nbt" -> 0;
        case "to_nether.snbt" -> 1;
        default -> 2;
    }).thenComparing(File::getName);

    public static TemplateCatalog catalogFor(ServerPlayer player) {
        Map<String, TemplateOffer> prices = new HashMap<>();
        for (String name : PAID_TEMPLATES.keySet()) prices.put(name, serverOffer(name));
        return new TemplateCatalog(TEMPLATE_NAMES, Set.copyOf(TemplateAccess.allowedNames(player)), PERMISSION_HINTS, prices);
    }

    public static boolean requiresPayment(String canonicalName) {
        return PAID_TEMPLATES.containsKey(canonicalName);
    }

    public static TemplateOffer serverOffer(String canonicalName) {
        TemplateInfo info = PAID_TEMPLATES.get(canonicalName);
        return info == null ? TemplateOffer.FREE : TemplatePurchase.quote(info.price(), info.currency());
    }

    public static TemplateOffer clientOffer(String name) {
        return clientCatalog.offer(name);
    }

    public static void updateClientCatalog(TemplateCatalog catalog) {
        if (!clientCatalog.equals(catalog)) {
            clientCatalog = catalog;
            clientRevision++;
        }
    }

    public static List<String> clientNames() {
        return clientCatalog.names();
    }

    public static int clientRevision() {
        return clientRevision;
    }

    public static boolean canUseClient(String name) {
        return clientCatalog.allowed().contains(name);
    }

    public static String permissionDescription(String name) {
        return clientCatalog.hints().getOrDefault(name, "");
    }

    public static List<String> getTemplateNames() {
        return TEMPLATE_NAMES;
    }

    /**
     * This provides a list with all the configured templates and its corresponding StructureTemplates.
     * <br>
     * Should mainly be used on server side. It's possible that there is too much data to sync all templates to the
     * client. Use {@link TemplateLoader#clientNames()} on client and request individual previews.
     */
    public static List<ConfiguredTemplate> getConfiguredTemplates() {
        List<ConfiguredTemplate> templates = new ArrayList<>(TEMPLATE_MAP.values());
        templates.sort(Comparator.comparing(ConfiguredTemplate::getName));
        return templates;
    }

    public static void setTemplate(ConfiguredTemplate template) {
        TemplateLoader.setTemplate(template, Optional.empty());
    }

    public static void setTemplate(ConfiguredTemplate template, Optional<Integer> paletteIndex) {
        TEMPLATE = template;
        PALETTE_INDEX = paletteIndex;
    }

    public static StructureTemplate getTemplate() {
        if (TEMPLATE == null) {
            throw new IllegalStateException("Tried to access template before set.");
        }

        return TEMPLATE.getTemplate();
    }

    @Nullable
    public static ConfiguredTemplate getConfiguredTemplate(String name) {
        return TemplateLoader.getConfiguredTemplate(name, true);
    }

    @Nullable
    public static ConfiguredTemplate getConfiguredTemplate(String name, boolean randomPalette) {
        ConfiguredTemplate configuredTemplate = TEMPLATE_MAP.get(name.toLowerCase(Locale.ROOT));
        if (!randomPalette && configuredTemplate != null && PALETTE_INDEX.isPresent()
                && validPalette(configuredTemplate, PALETTE_INDEX.get())) {
            configuredTemplate = configuredTemplate.onlyWithPalette(PALETTE_INDEX.get());
        }

        return configuredTemplate;
    }

    private static boolean validPalette(ConfiguredTemplate template, int index) {
        return index >= 0 && index < template.getTemplate().palettes.size();
    }

    public static ConfiguredTemplate getConfiguredTemplate() {
        return TEMPLATE;
    }

    public static NetherPortalTemplate getNetherPortalTemplate() {
        return NETHER_PORTAL;
    }

    public static Set<TemplatesConfig.Spawn> getCurrentSpawns() {
        return TEMPLATE.getDefaultSpawns();
    }
}
