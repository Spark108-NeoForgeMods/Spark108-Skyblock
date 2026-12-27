package ru.spark108.skyblock.coremods;

import cpw.mods.modlauncher.api.ITransformer;
import ru.spark108.skyblock.coremods.compat.EnderIoCompat;
import ru.spark108.skyblock.coremods.compat.TeleportCakesCompat;
import net.neoforged.neoforgespi.coremod.ICoreMod;

import java.util.List;

public class SkyBlockCoreMod implements ICoreMod {

    @Override
    public Iterable<? extends ITransformer<?>> getTransformers() {
        return List.of(new WorldPresetCodec(), new TeleportCakesCompat(), new EnderIoCompat());
    }
}
