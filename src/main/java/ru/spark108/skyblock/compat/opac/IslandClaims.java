package ru.spark108.skyblock.compat.opac;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.IslandBounds;
import ru.spark108.skyblock.protection.SpawnProtection;
import xaero.pac.common.claims.action.api.ClaimingAction;
import xaero.pac.common.claims.api.SpecialClaimOwners;
import xaero.pac.common.claims.player.api.IPlayerClaimPosListAPI;
import xaero.pac.common.claims.player.api.IPlayerDimensionClaimsAPI;
import xaero.pac.common.claims.player.mode.api.ClaimingModes;
import xaero.pac.common.claims.player.mode.api.IClaimingModeAPI;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.claims.IServerClaimsManager;
import xaero.pac.common.server.claims.action.listener.api.IClaimActionListenerAPI;
import xaero.pac.common.server.claims.action.listener.override.api.ClaimActionPermissionOverride;
import xaero.pac.common.server.claims.action.listener.override.api.ClaimActionPermissionOverrideType;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.UUID;

public final class IslandClaims implements IClaimActionListenerAPI {
    private static final String BYPASS = "ru.spark108.skyblock.claims.bypass";
    public static final Component DENIED = Component.literal("На острове разрешены только административные приваты сервера.");
    private static final Component SPAWN_DENIED = Component.literal("На спауне запрещены личные приваты и загрузка чанков.");

    static void register(MinecraftServer server) {
        OpenPACServerAPI.get(server).getServerClaimsManager().getActionListenerManager().register(new IslandClaims());
    }

    static boolean isServerClaim(ServerLevel level, BlockPos pos) {
        var claim = OpenPACServerAPI.get(level.getServer()).getServerClaimsManager().get(level.dimension().location(), pos);
        return claim != null && SpecialClaimOwners.SERVER.equals(claim.getPlayerId());
    }

    static void clear(MinecraftServer server, ResourceLocation dimension) {
        var manager = OpenPACServerAPI.get(server).getServerClaimsManager();
        // OPAC updates the same collections on unclaim. Snapshot the dimension before removing claims.
        var chunks = manager.getPlayerInfoStream()
                .map(info -> info.getDimension(dimension))
                .filter(Objects::nonNull)
                .flatMap(IPlayerDimensionClaimsAPI::getStream)
                .flatMap(IPlayerClaimPosListAPI::getStream)
                .toList();
        for (ChunkPos chunk : chunks) {
            manager.unclaim(dimension, chunk.x, chunk.z);
        }
    }

    // Both the map and command paths replace the actor with the server UUID before invoking listeners.
    public static boolean canManage(ServerPlayer actor, IClaimingModeAPI mode, IServerClaimsManager<?, ?, ?> manager) {
        return actor != null && mode == ClaimingModes.SERVER && IslandAccess.has(actor, BYPASS)
                && manager.getPermissionHandler().playerHasServerClaimPermission(actor);
    }

    @Override
    public String getName() {
        return "[Spark108] SkyBlock";
    }

    @Override
    public ClaimActionPermissionOverride overrideClaimingActionPermission(UUID owner, ResourceLocation dimension,
            int x, int z, ClaimingAction action, IServerClaimsManagerAPI manager,
            ClaimActionPermissionOverride previous, MinecraftServer server) {
        Component denial = checkClaim(server, owner, dimension, x, z, action);
        return denial == null ? previous : new ClaimActionPermissionOverride(ClaimActionPermissionOverrideType.INTERRUPT, denial);
    }

    @Nullable
    public static Component checkClaim(MinecraftServer server, UUID owner, ResourceLocation dimension, int x, int z,
            ClaimingAction action) {
        if (action == ClaimingAction.UNCLAIM || action == ClaimingAction.UNFORCELOAD) return null;
        if (SpawnProtection.claimRestricted(server, dimension, x, z)) {
            return SpecialClaimOwners.SERVER.equals(owner) ? null : SPAWN_DENIED;
        }
        if (!IslandAccess.isIsland(dimension)) return null;
        // Large selections are processed over several ticks. The team may have been deleted in the meantime.
        Team team = IslandAccess.team(server, dimension);
        if (team == null || !SpecialClaimOwners.SERVER.equals(owner)) {
            return DENIED;
        }
        if (action == ClaimingAction.FORCELOAD) {
            IslandBounds bounds = IslandAccess.bounds(team);
            ChunkPos chunk = new ChunkPos(x, z);
            if (!bounds.contains(chunk.getMinBlockX(), chunk.getMinBlockZ())
                    || !bounds.contains(chunk.getMaxBlockX(), chunk.getMaxBlockZ())) {
                return Component.literal("Загружаемый чанк выходит за границы острова.");
            }
        }
        return null;
    }

    @Override
    public void handleSuccessfulClaimingAction(UUID owner, ResourceLocation dimension, int x, int z,
            ClaimingAction action, IServerClaimsManagerAPI manager, MinecraftServer server) {}
}
