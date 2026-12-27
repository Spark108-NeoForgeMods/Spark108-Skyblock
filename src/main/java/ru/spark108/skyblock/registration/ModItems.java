package ru.spark108.skyblock.registration;

import ru.spark108.skyblock.item.ItemStructureSaver;
import net.minecraft.world.item.Item;
import org.moddingx.libx.annotation.registration.RegisterClass;

@RegisterClass(registry = "ITEM")
public class ModItems {

    public static final Item structureSaver = new ItemStructureSaver();
}
