package ru.spark108.skyblock.config.common;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.moddingx.libx.config.Config;
import org.moddingx.libx.config.validate.IntRange;

public class CadmusConfig {

    @Config("The chunks of the spawn will be claimed automatically as admin claims.")
    public static boolean protectSpawnChunks = true;

    @Config("Дополнительные чанки вокруг центра для административного привата Cadmus.")
    @IntRange(min = 0, max = 64)
    public static int claimRadius = 0;

    @Config("The display name of spawn chunk claim")
    public static Component displayName = Component.literal("[Spark108] SkyBlock Spawn").withStyle(ChatFormatting.LIGHT_PURPLE);
}
