package ru.spark108.skyblock;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import ru.spark108.skyblock.client.ClientEventListener;
import ru.spark108.skyblock.compat.ftbquests.IslandExpansionReward;
import ru.spark108.skyblock.compat.heracles.HeraclesCompat;
import ru.spark108.skyblock.compat.minemention.MineMentionCompat;
import ru.spark108.skyblock.config.common.PermissionsConfig;
import ru.spark108.skyblock.config.SkyBlockConfigs;
import ru.spark108.skyblock.datagen.*;
import ru.spark108.skyblock.network.SkyNetwork;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.util.SkyPaths;
import ru.spark108.skyblock.world.presets.BiomeParametersPreset;
import net.minecraft.Util;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import ru.spark108.skyblock.gui.ClientEventHandler;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.moddingx.libx.datagen.DatagenSystem;
import org.moddingx.libx.mod.ModXRegistration;
import org.moddingx.libx.registration.RegistrationBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(SkyBlock.MOD_ID)
public final class SkyBlock extends ModXRegistration {
    public static final java.util.List<String> COMMAND_ALIASES = java.util.List.of("skyblock", "sky", "is");

    public static final String MOD_ID = "spark108_skyblock";
    private static final Logger LOGGER = LoggerFactory.getLogger(SkyBlock.class);
    private static SkyBlock instance;
    private final SkyNetwork network;
    public static final Gson PRETTY_GSON = Util.make(() -> {
        GsonBuilder gsonbuilder = new GsonBuilder();
        gsonbuilder.disableHtmlEscaping();
        gsonbuilder.setLenient();
        gsonbuilder.setPrettyPrinting();
        return gsonbuilder.create();
    });

    public SkyBlock(IEventBus bus, Dist dist) {
        instance = this;
        this.network = new SkyNetwork(this);

        SkyPaths.initialize();
        SkyBlockConfigs.register();
        NeoForge.EVENT_BUS.register(new SpawnProtectionEvents());

        if (dist == Dist.CLIENT) {
            bus.register(new ClientEventListener());
            NeoForge.EVENT_BUS.register(new ClientEventHandler(bus));
        }

        DatagenSystem.create(this, system -> {
            system.addRegistryProvider(WorldPresetProvider::new);
            system.addRegistryProvider(SkyblockBiomeParameters::new);
            system.addDataProvider(ItemModelProvider::new);
            system.addDataProvider(ModTagProvider::new);
            system.addDataProvider(BlockStatesProvider::new);
        });
    }

    @Override
    protected void setup(FMLCommonSetupEvent event) {
        if (ModList.get().isLoaded("ftbquests")) {
            event.enqueueWork(() -> IslandExpansionReward.register());
        }

        if (ModList.get().isLoaded("minemention")) {
            MineMentionCompat.register();
        }

        if (ModList.get().isLoaded(HeraclesCompat.MODID)) {
            HeraclesCompat.registerHeracles();
        }

        TemplateLoader.updateTemplates();
        SkyPaths.generateDefaultFiles(null);

        if (PermissionsConfig.forceSkyblockCheck) {
            SkyBlock.getLogger().warn("'forceSkyblockCheck' is enabled");
        }

        MultiNoiseBiomeSourceParameterList.Preset.BY_NAME.put(BiomeParametersPreset.FILTERED_OVERWORLD.id(), BiomeParametersPreset.FILTERED_OVERWORLD);
    }

    @Override
    protected void clientSetup(FMLClientSetupEvent event) {
        if (ModList.get().isLoaded(HeraclesCompat.MODID)) {
            HeraclesCompat.registerHeraclesClient();
        }
    }

    public static SkyBlock getInstance() {
        return instance;
    }

    public static SkyNetwork getNetwork() {
        return instance.network;
    }

    public static Logger getLogger() {
        return LOGGER;
    }

    @Override
    protected void initRegistration(RegistrationBuilder builder) {
        // NO-OP
    }
}
