package ru.spark108.skyblock.compat.minemention;

import ru.spark108.skyblock.SkyBlock;
import io.github.noeppi_noeppi.mods.minemention.api.SpecialMentions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public class MineMentionCompat {

    public static void updateMentions(ServerPlayer player) {
        SpecialMentions.notifyAvailabilityChange(player);
    }

    public static void register() {
        SpecialMentions.registerMention(ResourceLocation.fromNamespaceAndPath(SkyBlock.getInstance().modid, "sky_team"), "sky_team", TeamMention.INSTANCE);
    }
}
