package ru.spark108.skyblock.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.MinecartHopper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin(MinecartHopper.class)
abstract class SpawnHopperCartMixin {
    @Inject(method = "suckInItems", at = @At("HEAD"), cancellable = true)
    private void spark108$beforePickup(CallbackInfoReturnable<Boolean> ci) {
        MinecartHopper cart = (MinecartHopper)(Object)this;
        if (cart.level() instanceof ServerLevel level && SpawnProtectionConfig.blockAutomation
                && SpawnProtection.active(level, cart.blockPosition())) ci.setReturnValue(false);
    }
}
