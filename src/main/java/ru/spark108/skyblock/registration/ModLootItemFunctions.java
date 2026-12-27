package ru.spark108.skyblock.registration;

import ru.spark108.skyblock.template.SpreadMapFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import org.moddingx.libx.annotation.registration.RegisterClass;

@RegisterClass(registry = "LOOT_FUNCTION_TYPE")
public class ModLootItemFunctions {

    public static final LootItemFunctionType<SpreadMapFunction> spreadMap = new LootItemFunctionType<>(SpreadMapFunction.CODEC);
}
