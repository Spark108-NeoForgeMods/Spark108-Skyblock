package ru.spark108.skyblock.compat.opac.mixin;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.compat.opac.IslandClaims;
import ru.spark108.skyblock.protection.IslandAccess;
import xaero.pac.common.claims.player.mode.api.IClaimingModeAPI;
import xaero.pac.common.server.IServerData;
import xaero.pac.common.server.claims.command.ClaimsClaimCommands;

import java.util.UUID;

@Mixin(value = ClaimsClaimCommands.class, remap = false)
abstract class ClaimCommandsMixin {
    // Both OPAC claim and forceload commands resolve their input owner here before impersonation.
    @Inject(method = "getClaimInputPlayerId", at = @At("HEAD"), cancellable = true)
    private static void spark108$checkCommand(CommandContext<CommandSourceStack> context, ServerPlayer actor,
            String tooManyTargets, String invalidTarget, IServerData<?, ?> data, boolean another,
            IClaimingModeAPI mode, CallbackInfoReturnable<UUID> result) throws CommandSyntaxException {
        if (tooManyTargets == null && invalidTarget == null) {
            return; // Tab completion only.
        }
        ServerLevel target;
        try {
            target = DimensionArgument.getDimension(context, "dimension");
        } catch (IllegalArgumentException missingArgument) {
            target = actor == null ? context.getSource().getLevel() : actor.serverLevel();
        }
        if (IslandAccess.isIsland(target.dimension().location())
                && !IslandClaims.canManage(actor, mode, data.getServerClaimsManager())) {
            context.getSource().sendFailure(IslandClaims.DENIED);
            result.setReturnValue(null);
        }
    }
}
