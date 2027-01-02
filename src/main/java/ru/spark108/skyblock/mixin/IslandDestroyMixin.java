package ru.spark108.skyblock.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.compat.opac.OpacCompat;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin(Level.class)
abstract class IslandDestroyMixin {
    // Level.destroyBlock creates drops before it checks if the write succeeded.
    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void spark108$beforeDrops(BlockPos pos, boolean drops, Entity actor, int depth, CallbackInfoReturnable<Boolean> ci) {
        if (!((Object)this instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        if (actor instanceof Player player && SpawnProtection.active(level, pos)
                && (SpawnProtectionConfig.blockBreaking || player instanceof FakePlayer && SpawnProtectionConfig.blockAutomation)
                && !SpawnProtection.bypass(player)) {
            ci.setReturnValue(false);
            return;
        }
        var team = IslandAccess.team(level);
        if (team == null) return;
        boolean allowed = actor instanceof Player player
                ? IslandAccess.permitted(team, player, "build") && IslandAccess.travel(team).contains(pos)
                : IslandAccess.bounds(team).contains(pos);
        if (!allowed || (OpacCompat.isServerClaim(level, pos)
                && !(actor instanceof Player player && IslandAccess.bypass(player)))) ci.setReturnValue(false);
    }
}
