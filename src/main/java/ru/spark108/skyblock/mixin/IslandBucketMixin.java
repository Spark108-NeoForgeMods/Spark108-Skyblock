package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.compat.opac.OpacCompat;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin(BucketItem.class)
abstract class IslandBucketMixin {
    @Unique
    private static boolean spark108$allowed(Level world, Player player, BlockPos pos) {
        if (!(world instanceof ServerLevel level)) return true;
        if (SpawnProtectionConfig.blockFluids && SpawnProtection.active(level, pos)
                && !SpawnProtection.bypass(player)) return false;
        var team = IslandAccess.team(level);
        return team == null || IslandAccess.bounds(team).contains(pos)
                && (player == null || IslandAccess.permitted(team, player, "buckets"))
                && (!OpacCompat.isServerClaim(level, pos) || player != null && IslandAccess.bypass(player));
    }

    // Buckets raycast again, potentially hitting a different block than the right-click event.
    @WrapOperation(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;mayInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean spark108$checkSource(Level world, Player player, BlockPos pos, Operation<Boolean> original) {
        return spark108$allowed(world, player, pos) && original.call(world, player, pos);
    }

    @Inject(method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true)
    private void spark108$checkDestination(Player player, Level world, BlockPos pos, BlockHitResult hit,
                                           ItemStack stack, CallbackInfoReturnable<Boolean> ci) {
        if (!spark108$allowed(world, player, pos)) ci.setReturnValue(false);
    }
}
