package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.spark108.skyblock.protection.PistonPullSync;

@Mixin(ServerLevel.class)
abstract class IslandPistonEventMixin implements PistonPullSync.Holder {
    @Unique private final PistonPullSync spark108$pullSync = new PistonPullSync();

    @Override
    public PistonPullSync spark108$pullSync() {
        return spark108$pullSync;
    }

    @Inject(method = "doBlockEvent", at = @At("HEAD"), require = 1)
    private void spark108$beginEvent(BlockEventData event, CallbackInfoReturnable<Boolean> ci) {
        spark108$pullSync.beginEvent();
    }

    // Only the packet reads paramA in runBlockEvents. Keep the original action in doBlockEvent.
    @WrapOperation(method = "runBlockEvents", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/BlockEventData;paramA()I"), require = 1)
    private int spark108$clientPistonAction(BlockEventData event, Operation<Integer> original) {
        int action = original.call(event);
        return event.block() instanceof PistonBaseBlock ? spark108$pullSync.clientAction(event.pos(), action) : action;
    }
}
