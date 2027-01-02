package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin(FallingBlockEntity.class)
abstract class SpawnFallingBlockMixin {
    // Use vanilla's failed-landing path. It discards the entity and handles the item drop exactly once.
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;canBeReplaced(Lnet/minecraft/world/item/context/BlockPlaceContext;)Z"))
    private boolean spark108$canLand(BlockState state, BlockPlaceContext context, Operation<Boolean> original) {
        if (context.getLevel() instanceof ServerLevel level && SpawnProtectionConfig.blockAutomation
                && SpawnProtection.active(level, context.getClickedPos())) return false;
        return original.call(state, context);
    }
}
