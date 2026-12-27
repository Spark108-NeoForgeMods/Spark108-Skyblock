package ru.spark108.skyblock.mixin;

import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// NeoForge exposes the tracker but keeps the key class package-private.
@Mixin(targets = "net.neoforged.neoforge.common.world.chunk.ForcedChunkManager$TicketOwner", remap = false)
public interface IslandTicketOwner {
    @Accessor("id") ResourceLocation spark108$controller();
    @Accessor("owner") Comparable<?> spark108$owner();
}
