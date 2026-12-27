package ru.spark108.skyblock.compat.journeymap;

import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.display.PolygonOverlay;
import journeymap.api.v2.client.model.MapPolygon;
import journeymap.api.v2.client.model.ShapeProperties;
import journeymap.api.v2.common.JourneyMapPlugin;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.IslandBounds;

import java.util.Objects;

// Only JourneyMap discovers this class. Neither server nor plain clients resolve its API.
@JourneyMapPlugin(apiVersion = IClientAPI.API_VERSION, require = false)
public final class IslandMapPlugin implements IClientPlugin {
    @Override public String getModId() { return SkyBlock.MOD_ID; }

    @Override
    public void initialize(IClientAPI api) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) new ClientOverlay(api);
    }

    private static final class ClientOverlay {
        private final IClientAPI api;
        private PolygonOverlay overlay;
        private ResourceKey<Level> dimension;
        private IslandBounds displayed;
        private int ticks;
        private boolean reported;

        ClientOverlay(IClientAPI api) {
            this.api = api;
            NeoForge.EVENT_BUS.addListener(this::tick);
            NeoForge.EVENT_BUS.addListener(this::logout);
            SkyBlock.getLogger().info("JourneyMap island boundaries enabled");
        }

        private void logout(ClientPlayerNetworkEvent.LoggingOut event) {
            clear();
        }

        private void clear() {
            if (overlay != null) api.remove(overlay);
            overlay = null;
            displayed = null;
            dimension = null;
        }

        private void tick(ClientTickEvent.Post event) {
            var level = Minecraft.getInstance().level;
            if (level == null || level.dimension() != dimension) clear();
            if (level == null || ++ticks % 10 != 0) return;
            var id = IslandAccess.islandId(level.dimension().location());
            var team = id == null ? null : SkyblockSavedData.get(level).getTeam(id);
            if (team == null || team.policy().radius() == -1) {
                clear();
                return;
            }
            var bounds = IslandAccess.bounds(team);
            if (Objects.equals(displayed, bounds) && api.exists(overlay)) return;
            clear();
            int x = bounds.x(), z = bounds.z(), r = bounds.radius();
            var polygon = new MapPolygon(new BlockPos(x-r, 0, z-r), new BlockPos(x+r, 0, z-r),
                    new BlockPos(x+r, 0, z+r), new BlockPos(x-r, 0, z+r));
            var style = new ShapeProperties().setStrokeColor(0x33dccc).setStrokeOpacity(0.95f)
                    .setStrokeWidth(2.5f).setFillColor(0x33dccc).setFillOpacity(0.06f);
            try {
                var next = new PolygonOverlay(SkyBlock.MOD_ID, level.dimension(), style, polygon);
                api.show(next);
                overlay = next;
                dimension = level.dimension();
                displayed = bounds;
                reported = false;
            } catch (Exception error) {
                if (!reported) SkyBlock.getLogger().warn("JourneyMap could not display island bounds", error);
                reported = true;
            }
        }
    }
}
