package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin({DispenserBlock.class, CrafterBlock.class})
abstract class SpawnDispenseMixin {
    // DropperBlock inherits this tick. Cancel before the machine takes anything from its inventory.
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void spark108$beforeDispense(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!SpawnProtectionConfig.blockAutomation) return;
        Direction output = state.hasProperty(BlockStateProperties.ORIENTATION)
                ? state.getValue(BlockStateProperties.ORIENTATION).front() : state.getValue(DispenserBlock.FACING);
        if (SpawnProtection.active(level, pos) || SpawnProtection.active(level, pos.relative(output))) ci.cancel();
    }
}
