package ru.spark108.skyblock.mixin;

import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.protection.IslandAccess;

@Mixin(ServerLevel.class)
abstract class IslandForceloadMixin {
    @Inject(method = "setChunkForced", at = @At("HEAD"), cancellable = true)
    private void spark108$checkForce(int x, int z, boolean add, CallbackInfoReturnable<Boolean> ci) {
        if (add && !IslandAccess.canForce((ServerLevel)(Object)this, x, z)) ci.setReturnValue(false);
    }
}
