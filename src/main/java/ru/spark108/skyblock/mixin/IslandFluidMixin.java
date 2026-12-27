package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.spark108.skyblock.compat.opac.OpacCompat;
import ru.spark108.skyblock.protection.IslandAccess;

@Mixin(FlowingFluid.class)
abstract class IslandFluidMixin {
    // Water drops the replaced block before attempting the write. Deny the whole operation first.
    @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
    private void spark108$beforeSpread(LevelAccessor world, BlockPos pos, BlockState old, Direction direction,
                                       FluidState fluid, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level)) return;
        var team = IslandAccess.team(level);
        if (team != null && (!IslandAccess.bounds(team).contains(pos)
                || OpacCompat.isServerClaim(level, pos))) ci.cancel();
    }
}
