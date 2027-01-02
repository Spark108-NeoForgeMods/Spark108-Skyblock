package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin(TurtleEggBlock.class)
abstract class SpawnTurtleEggMixin {
    // Stepping on an egg changes its count directly, without a break or trample event.
    @Inject(method = "destroyEgg", at = @At("HEAD"), cancellable = true, require = 1)
    private void spark108$trample(Level level, BlockState state, BlockPos pos, Entity entity, int chance, CallbackInfo ci) {
        if (SpawnProtection.active(level, pos) && (entity instanceof Player player
                ? SpawnProtectionConfig.blockBreaking && !SpawnProtection.bypass(player)
                : SpawnProtectionConfig.blockMobGriefing)) ci.cancel();
    }
}
