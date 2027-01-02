package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.spark108.skyblock.protection.SpawnMechanisms;

import java.util.List;

@Mixin(BasePressurePlateBlock.class)
abstract class SpawnPressurePlateMixin {
    @ModifyExpressionValue(method = "getEntityCount", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static List<? extends Entity> spark108$plateTriggers(List<? extends Entity> entities,
                                                                Level level, AABB area, Class<? extends Entity> type) {
        return SpawnMechanisms.triggers(entities, level, BlockPos.containing(area.getCenter()));
    }
}
