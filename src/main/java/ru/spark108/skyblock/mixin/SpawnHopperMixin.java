package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

import java.util.function.BooleanSupplier;

@Mixin(HopperBlockEntity.class)
abstract class SpawnHopperMixin {
    // Both the scheduled transfer and collision with a dropped item enter tryMoveItems.
    @Inject(method = "tryMoveItems", at = @At("HEAD"), cancellable = true)
    private static void spark108$beforeTransfer(Level world, BlockPos pos, BlockState state, HopperBlockEntity hopper,
                                                BooleanSupplier pickup, CallbackInfoReturnable<Boolean> ci) {
        if (!(world instanceof ServerLevel level) || !SpawnProtectionConfig.blockAutomation) return;
        if (SpawnProtection.active(level, pos) || SpawnProtection.active(level, pos.relative(state.getValue(HopperBlock.FACING)))) {
            ci.setReturnValue(false);
        }
    }
}
