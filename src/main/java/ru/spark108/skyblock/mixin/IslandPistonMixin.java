package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.PistonPullSync;
import ru.spark108.skyblock.protection.ProtectionEvents;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin(PistonBaseBlock.class)
abstract class IslandPistonMixin {
    // At PistonEvent.Pre a retracting sticky piston still has its head. Examine the actual move plan.
    @WrapOperation(method = "moveBlocks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z"))
    private boolean spark108$checkPlan(PistonStructureResolver plan, Operation<Boolean> resolve, Level world,
                                       BlockPos piston, Direction facing, boolean extending) {
        if (!resolve.call(plan)) return false;
        if (!(world instanceof ServerLevel level)
                || !spark108$touchesSpawn(level, plan) && ProtectionEvents.allowedMove(level, plan)) return true;
        if (!extending) ((PistonPullSync.Holder) level).spark108$pullSync().deny(piston);
        return false;
    }

    // In a shared world both the base and head may be outside the protected square.
    @Unique
    private static boolean spark108$touchesSpawn(ServerLevel level, PistonStructureResolver plan) {
        if (!SpawnProtectionConfig.blockPistons) return false;
        Direction direction = plan.getPushDirection();
        for (BlockPos pos : plan.getToPush()) {
            if (SpawnProtection.active(level, pos) || SpawnProtection.active(level, pos.relative(direction))) return true;
        }
        for (BlockPos pos : plan.getToDestroy()) {
            if (SpawnProtection.active(level, pos)) return true;
        }
        return false;
    }
}
