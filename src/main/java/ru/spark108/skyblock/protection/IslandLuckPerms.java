package ru.spark108.skyblock.protection;

import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;

import java.util.*;

final class IslandLuckPerms {
    private static final String KEY = "ru.spark108.skyblock.size";
    private static final Set<UUID> LOADING = new HashSet<>();

    private IslandLuckPerms() {}

    static boolean has(ServerPlayer player, String key, boolean fallback) {
        try {
            User user = LuckPermsProvider.get().getUserManager().getUser(player.getUUID());
            if (user == null) return false;
            var result = user.getCachedData().getPermissionData().checkPermission(key);
            return result == net.luckperms.api.util.Tristate.UNDEFINED ? fallback : result.asBoolean();
        } catch (IllegalStateException unavailable) {
            return false;
        }
    }

    static void refresh(MinecraftServer server, Team team) {
        UUID owner = team.policy().owner();
        if (owner == null || LOADING.contains(owner)) return;
        try {
            var manager = LuckPermsProvider.get().getUserManager();
            User loaded = manager.getUser(owner);
            if (loaded != null) {
                apply(team, loaded);
                return;
            }
            LOADING.add(owner);
            manager.loadUser(owner).whenComplete((user, failure) -> server.execute(() -> {
                LOADING.remove(owner);
                if (failure != null) {
                    SkyBlock.getLogger().warn("Cannot refresh island size for {}", owner, failure);
                    return;
                }
                try {
                    if (server.isRunning() && team.policy().isOwner(owner)
                            && SkyblockSavedData.get(server.overworld()).getTeam(team.getId()) == team) {
                        apply(team, user);
                    }
                } finally {
                    if (server.getPlayerList().getPlayer(owner) == null) manager.cleanupUser(user);
                }
            }));
        } catch (IllegalStateException unavailable) {
            LOADING.remove(owner);
            // Keep the last confirmed radius while the permissions service is starting.
        }
    }

    static void clear() {
        LOADING.clear();
    }

    private static void apply(Team team, User user) {
        var values = user.getCachedData().getMetaData().getMeta().getOrDefault(KEY, List.of());
        if (team.policy().updatePermission(IslandBounds.largest(values), System.currentTimeMillis())) {
            team.updateLastChanged();
        }
    }
}
