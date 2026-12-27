package ru.spark108.skyblock.protection;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyblockSavedData;

/** Server shop hook. The caller must compute both price and target radius from its own catalogue. */
public final class IslandExpansion {
    private IslandExpansion() {}

    public static boolean purchase(ServerPlayer player, int radius, double price) {
        MinecraftServer server = player.serverLevel().getServer();
        if (!server.isSameThread() || !Double.isFinite(price) || price <= 0 || !ModList.get().isLoaded("spark108_economyapi")) return false;
        var team = SkyblockSavedData.get(server.overworld()).getTeamFromPlayer(player);
        if (team == null || !team.policy().isOwner(player.getUUID()) || radius > IslandBounds.MAX_RADIUS
                || radius <= Math.max(team.policy().purchasedRadius(), ru.spark108.skyblock.config.common.BorderConfig.defaultRadius)) return false;
        try {
            // Resolve the optional sibling mod lazily, including the result contract before charging.
            Class<?> api = Class.forName("ru.spark108.economyapi.SparkEconomyApi");
            var withdraw = api.getMethod("withdraw", MinecraftServer.class, java.util.UUID.class, double.class);
            var success = withdraw.getReturnType().getMethod("success");
            if (!Boolean.TRUE.equals(success.invoke(withdraw.invoke(null, server, player.getUUID(), price)))) return false;
        } catch (ReflectiveOperationException error) {
            SkyBlock.getLogger().error("Cannot complete island expansion for {}", player.getUUID(), error);
            return false;
        }
        team.policy().purchase(radius);
        team.updateLastChanged();
        return true;
    }
}
