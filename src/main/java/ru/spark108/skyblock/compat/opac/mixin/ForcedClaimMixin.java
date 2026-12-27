package ru.spark108.skyblock.compat.opac.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.compat.opac.IslandClaims;
import xaero.pac.common.claims.action.api.ClaimingAction;
import xaero.pac.common.claims.player.PlayerChunkClaim;
import xaero.pac.common.claims.result.api.ClaimResult;
import xaero.pac.common.server.claims.ServerClaimsManager;

import java.util.UUID;

@Mixin(value = ServerClaimsManager.class, remap = false)
abstract class ForcedClaimMixin {
    @Shadow private MinecraftServer server;

    // OPAC skips its action listeners for forced requests, including queued admin selections.
    @Inject(method = "tryToClaimHelper", at = @At("HEAD"), cancellable = true)
    private void spark108$checkForcedClaims(ResourceLocation dimension, UUID owner, int subConfig, int fromX,
            int fromZ, int x, int z, boolean loaded, boolean force, boolean isServer, int limit,
            ClaimingAction action, CallbackInfoReturnable<ClaimResult<PlayerChunkClaim>> result) {
        if (force) {
            Component denial = IslandClaims.checkClaim(server, owner, dimension, x, z, action);
            if (denial != null) {
                result.setReturnValue(new ClaimResult<>(null, ClaimResult.Type.ADDON_INTERRUPTS, denial));
            }
        }
    }
}
