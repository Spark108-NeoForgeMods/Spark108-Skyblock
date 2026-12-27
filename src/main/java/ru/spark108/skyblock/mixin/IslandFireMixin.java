package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.spark108.skyblock.config.common.ProtectionConfig;
import ru.spark108.skyblock.protection.IslandAccess;

@Mixin(FireBlock.class)
abstract class IslandFireMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void spark108$fireTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!ProtectionConfig.enabled) return;
        var team = IslandAccess.team(level);
        if (team != null && !team.policy().enabled("fire_spread")) {
            level.scheduleTick(pos, state.getBlock(), 40);
            ci.cancel();
        }
    }
}
