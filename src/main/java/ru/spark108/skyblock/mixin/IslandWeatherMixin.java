package ru.spark108.skyblock.mixin;

import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.spark108.skyblock.world.IslandWorldView;

@Mixin(ServerLevel.class)
abstract class IslandWeatherMixin {
    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
    private void spark108$keepLocalWeather(CallbackInfo ci) {
        if (!IslandWorldView.of((ServerLevel)(Object)this).settings().weather().equals("reset")) ci.cancel();
    }
}
