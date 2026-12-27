package ru.spark108.skyblock.mixin;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.protection.IslandAccess;

@Mixin(value = TicketController.class, remap = false)
abstract class IslandTicketMixin {
    @Inject(method = {
            "forceChunk(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;IIZZ)Z",
            "forceChunk(Lnet/minecraft/server/level/ServerLevel;Ljava/util/UUID;IIZZ)Z"
    }, at = @At("HEAD"), cancellable = true)
    private void spark108$checkTicket(ServerLevel level, @Coerce Object owner, int x, int z, boolean add,
                                      boolean ticking, CallbackInfoReturnable<Boolean> ci) {
        if (add && !IslandAccess.canForce(level, x, z)) ci.setReturnValue(false);
    }
}
