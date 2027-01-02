package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin({LayeredCauldronBlock.class, PowderSnowBlock.class})
abstract class SpawnExtinguishMixin {
    // Extinguish the entity normally without consuming the cauldron or destroying powder snow.
    @WrapOperation(method = "entityInside", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;mayInteract(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean spark108$consume(Entity entity, Level level, BlockPos pos, Operation<Boolean> original) {
        if ((SpawnProtectionConfig.blockBreaking || SpawnProtectionConfig.blockFluids)
                && SpawnProtection.active(level, pos)
                && !(entity instanceof Player player && SpawnProtection.bypass(player))) return false;
        return original.call(entity, level, pos);
    }
}
