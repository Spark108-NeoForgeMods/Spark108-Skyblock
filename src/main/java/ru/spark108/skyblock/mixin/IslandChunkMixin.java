package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.limits.IslandCounts;
import ru.spark108.skyblock.protection.IslandAccess;

@Mixin(LevelChunk.class)
abstract class IslandChunkMixin {
    @Inject(method = "setBlockState", at = @At("HEAD"), cancellable = true)
    private void spark108$beforeWrite(BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> result) {
        LevelChunk chunk = (LevelChunk)(Object)this;
        if (!(chunk.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !IslandAccess.isIsland(level.dimension().location())) return;
        var team = IslandAccess.team(level);
        if (team == null) return;
        BlockState old = chunk.getBlockState(pos);
        if (old == state) return;
        if (!level.restoringBlockSnapshots && !IslandAccess.bounds(team).contains(pos)
                && !(IslandAccess.travel(team).contains(pos)
                    && (state.isAir() || state == old.getFluidState().createLegacyBlock()))) {
            result.setReturnValue(null);
            return;
        }
        // Run before onRemove/onPlace, which can themselves change this or another block.
        if (!IslandCounts.change(level, team, pos, old.getBlock(), state.getBlock())) result.setReturnValue(null);
    }

    @Inject(method = "setBlockEntity", at = @At("RETURN"))
    private void spark108$reserveMovingBlock(BlockEntity entity, CallbackInfo ci) {
        if (entity instanceof PistonMovingBlockEntity piston
                && ((LevelChunk)(Object)this).getLevel() instanceof ServerLevel level && level.getServer().isSameThread()
                && ((LevelChunk)(Object)this).getBlockEntities().get(entity.getBlockPos()) == entity) {
            IslandCounts.reserve(level, piston);
        }
    }
}
