package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.spark108.skyblock.compat.opac.OpacCompat;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin(FlowingFluid.class)
abstract class IslandFluidMixin {
    // A scheduled tick can replace the fluid itself before attempting to spread to a neighbour.
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void spark108$freezeFlow(Level world, BlockPos pos, FluidState fluid, CallbackInfo ci) {
        if (world instanceof ServerLevel level && SpawnProtectionConfig.blockFluids
                && SpawnProtection.active(level, pos)) ci.cancel();
    }

    // Water drops the replaced block before attempting the write. Deny the whole operation first.
    @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
    private void spark108$beforeSpread(LevelAccessor world, BlockPos pos, BlockState old, Direction direction,
                                       FluidState fluid, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level)) return;
        if (SpawnProtectionConfig.blockFluids && SpawnProtection.active(level, pos)) {
            ci.cancel();
            return;
        }
        var team = IslandAccess.team(level);
        if (team != null && (!IslandAccess.bounds(team).contains(pos)
                || OpacCompat.isServerClaim(level, pos))) ci.cancel();
    }
}
