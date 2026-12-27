package ru.spark108.skyblock.compat.opac.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.spark108.skyblock.compat.opac.IslandClaims;
import ru.spark108.skyblock.protection.IslandAccess;
import xaero.pac.common.claims.action.request.ClaimActionRequest;
import xaero.pac.common.claims.result.api.AreaClaimResult;
import xaero.pac.common.claims.result.api.ClaimResult;
import xaero.pac.common.server.claims.ServerClaimsManager;
import xaero.pac.common.server.claims.player.request.PlayerClaimActionRequestHandler;
import xaero.pac.common.server.player.data.api.ServerPlayerDataAPI;

import java.util.Set;

@Mixin(value = PlayerClaimActionRequestHandler.class, remap = false)
abstract class ClaimMapRequestMixin {
    @Shadow @Final private ServerClaimsManager manager;

    @Inject(method = "onReceive", at = @At("HEAD"), cancellable = true)
    private void spark108$checkSelection(ServerPlayer actor, ClaimActionRequest request, CallbackInfo callback) {
        if (!IslandAccess.isIsland(request.getDimension())) {
            return;
        }
        var mode = request.getMode() == null ? ServerPlayerDataAPI.from(actor).getClaimingMode() : request.getMode();
        if (!IslandClaims.canManage(actor, mode, manager)) {
            // Return a normal result to clear the selection pending on the map client.
            var denied = new AreaClaimResult(Set.of(ClaimResult.Type.NO_SERVER_PERMISSION), Set.of(IslandClaims.DENIED),
                    request.getDimension(), request.getLeft(), request.getTop(), request.getRight(), request.getBottom());
            manager.getClaimsManagerSynchronizer().syncToPlayerClaimActionResult(denied, actor);
            callback.cancel();
        }
    }
}
