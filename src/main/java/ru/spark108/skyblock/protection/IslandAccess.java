package ru.spark108.skyblock.protection;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.config.common.ProtectionConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.regex.Pattern;

public final class IslandAccess {
    private static final Pattern ID = Pattern.compile("([0-9a-f]{8})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{12})_(main|overworld|nether)");
    private static final java.util.Map<ResourceLocation, UUID> IDS = new java.util.concurrent.ConcurrentHashMap<>();

    private IslandAccess() {}

    static void clear() { IDS.clear(); }

    public static boolean canForce(ServerLevel level, int x, int z) {
        Team team = team(level);
        if (team == null) return !isIsland(level.dimension().location());
        var bounds = bounds(team);
        var chunk = new net.minecraft.world.level.ChunkPos(x, z);
        return bounds.contains(chunk.getMinBlockX(), chunk.getMinBlockZ())
                && bounds.contains(chunk.getMaxBlockX(), chunk.getMaxBlockZ());
    }

    public static boolean isIsland(ResourceLocation key) {
        return islandId(key) != null;
    }

    @Nullable
    public static UUID islandId(ResourceLocation key) {
        if (!key.getNamespace().equals(SkyBlock.MOD_ID)) return null;
        if ("spawn".equals(key.getPath())) return null;
        return IDS.computeIfAbsent(key, location -> {
            var match = ID.matcher(location.getPath());
            return match.matches() ? UUID.fromString(match.replaceFirst("$1-$2-$3-$4-$5")) : null;
        });
    }

    @Nullable
    public static Team team(MinecraftServer server, ResourceLocation key) {
        UUID id = islandId(key);
        return id == null || server.overworld() == null ? null : SkyblockSavedData.get(server.overworld()).getTeam(id);
    }

    @Nullable
    public static Team team(ServerLevel level) {
        return team(level.getServer(), level.dimension().location());
    }

    public static IslandBounds bounds(Team team) {
        BlockPos center = team.getIsland().getCenter();
        return new IslandBounds(center.getX(), center.getZ(), team.policy().radius());
    }

    public static IslandBounds travel(Team team) {
        BlockPos center = team.getIsland().getCenter();
        return new IslandBounds(center.getX(), center.getZ(), team.policy().travelRadius(System.currentTimeMillis()));
    }

    public static boolean has(ServerPlayer player, String node) {
        return has(player, node, false);
    }

    public static boolean luckPermsLoaded() {
        return ModList.get().isLoaded("luckperms");
    }

    public static boolean has(ServerPlayer player, String node, boolean fallback) {
        return !(player instanceof FakePlayer) && luckPermsLoaded()
                && IslandLuckPerms.has(player, node, fallback);
    }

    public static boolean administrator(ServerPlayer player) {
        return !(player instanceof FakePlayer) && (player.server.getPlayerList().isOp(player.getGameProfile())
                || has(player, "ru.spark108.skyblockgui.admin"));
    }

    public static boolean bypass(Player player) {
        return player instanceof ServerPlayer serverPlayer && !(player instanceof FakePlayer)
                && (administrator(serverPlayer) || has(serverPlayer, "ru.spark108.skyblock.admin.bypass"));
    }

    public static boolean manage(ServerPlayer player, Team team) {
        return team != null && !team.isSpawn() && (team.policy().isOwner(player.getUUID()) || bypass(player));
    }

    public static boolean canVisit(ServerPlayer player, Team team) {
        if (team.isSpawn() || team.hasPlayer(player) || bypass(player)
                || has(player, "ru.spark108.skyblockgui.moderator.visit")) return true;
        UUID id = player.getUUID();
        return !team.policy().banned().contains(id) && (team.allowsVisits() || team.policy().trusted().contains(id));
    }

    public static boolean permitted(Team team, Player player, String action) {
        if (!ProtectionConfig.enabled || team.hasPlayer(player) || bypass(player)) return true;
        UUID id = player.getUUID();
        if (team.policy().banned().contains(id)) return false;
        boolean trusted = team.policy().trusted().contains(id);
        if (!trusted && !team.allowsVisits()) return false;
        if (trusted && team.policy().enabled("trusted_" + action)) return true;
        return team.policy().enabled("guest_" + action);
    }

    public static void refresh(MinecraftServer server, Team team) {
        if (team.isSpawn()) return;
        if (team.policy().owner() != null && luckPermsLoaded()) {
            IslandLuckPerms.refresh(server, team);
        } else if (team.policy().updatePermission(0, System.currentTimeMillis())) {
            team.updateLastChanged();
        }
    }
}
