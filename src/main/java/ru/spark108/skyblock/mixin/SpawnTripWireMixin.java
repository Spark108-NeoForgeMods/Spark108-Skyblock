package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TripWireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.spark108.skyblock.protection.SpawnMechanisms;

import java.util.List;

@Mixin(TripWireBlock.class)
abstract class SpawnTripWireMixin {
    @ModifyExpressionValue(method = "checkPressed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<? extends Entity> spark108$wireTriggers(List<? extends Entity> entities, Level level, BlockPos pos) {
        return SpawnMechanisms.triggers(entities, level, pos);
    }
}
