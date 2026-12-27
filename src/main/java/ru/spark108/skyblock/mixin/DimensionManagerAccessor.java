package ru.spark108.skyblock.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

@Pseudo
@Mixin(targets = "net.commoble.infiniverse.internal.DimensionManager", remap = false)
public interface DimensionManagerAccessor {

    @Accessor("levelsPendingUnregistration")
    Set<ResourceKey<Level>> spark108$getLevelsPendingUnregistration();
}
