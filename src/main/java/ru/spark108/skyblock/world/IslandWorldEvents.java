package ru.spark108.skyblock.world;

import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.IslandAccess;

@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public final class IslandWorldEvents {
    private IslandWorldEvents() {}

    @SubscribeEvent
    public static void load(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) restore(level);
    }

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        // Some saved dimensions are registered before the overworld's data storage is ready.
        for (ServerLevel level : event.getServer().getAllLevels()) restore(level);
    }

    private static void restore(ServerLevel level) {
        Team team = IslandAccess.team(level);
        if (team != null) apply(level, team.worldSettings(level.dimension().location()));
    }

    @SubscribeEvent
    public static void chunk(ChunkEvent.Load event) {
        if (!(event.getChunk() instanceof LevelChunk chunk)
                || !IslandAccess.isIsland(chunk.getLevel().dimension().location())) return;
        var view = IslandWorldView.of(chunk.getLevel());
        for (var section : chunk.getSections()) ((IslandWorldView.Section) section).spark108$bindIsland(view);
    }

    static void apply(ServerLevel level, IslandWorldSettings settings) {
        var view = IslandWorldView.of(level);
        var previous = view.settings();
        if (settings.equals(previous)) return;
        if (!settings.weather().equals(previous.weather())) {
            // Infiniverse shares weather data with the overworld. Change only this level's local intensity.
            ServerLevel global = level.getServer().overworld();
            boolean natural = settings.weather().equals("reset");
            level.setRainLevel(natural ? global.rainLevel : settings.weather().equals("clear") ? 0F : 1F);
            level.setThunderLevel(natural ? global.thunderLevel : settings.weather().equals("thunder") ? 1F : 0F);
            for (var player : level.players()) {
                var state = level.isRaining() ? ClientboundGameEventPacket.START_RAINING : ClientboundGameEventPacket.STOP_RAINING;
                player.connection.send(new ClientboundGameEventPacket(state, 0F));
                player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, level.rainLevel));
                player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, level.thunderLevel));
            }
        }
        view.apply(level, settings);
    }
}
