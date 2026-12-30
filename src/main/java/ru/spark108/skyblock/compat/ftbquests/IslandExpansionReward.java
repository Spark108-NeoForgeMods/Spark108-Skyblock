package ru.spark108.skyblock.compat.ftbquests;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.util.NetworkHelper;
import dev.ftb.mods.ftbquests.net.NotifyRewardMessage;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.RewardType;
import dev.ftb.mods.ftbquests.quest.reward.RewardTypes;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.protection.IslandBounds;

/** Loaded on both sides only when FTB Quests is present. Claim ownership and repetition are handled by FTB. */
public final class IslandExpansionReward extends Reward {
    private static final String KEY = "ftbquests.reward." + SkyBlock.MOD_ID + ".island_expansion";
    private static final int MAX = IslandBounds.MAX_RADIUS - 1;
    private static RewardType type;
    private int radius = 1;

    private IslandExpansionReward(long id, Quest quest) {
        super(id, quest);
    }

    public static void register() {
        type = RewardTypes.register(ResourceLocation.fromNamespaceAndPath(SkyBlock.MOD_ID, "island_expansion"),
                IslandExpansionReward::new, () -> ItemIcon.getItemIcon(Items.GRASS_BLOCK));
    }

    @Override
    public RewardType getType() {
        return type;
    }

    @Override
    public void fillConfigGroup(ConfigGroup group) {
        super.fillConfigGroup(group);
        group.addInt("radius", radius, value -> radius = value, 1, 1, MAX).setNameKey(KEY + ".radius");
    }

    @Override
    public void writeData(CompoundTag tag, HolderLookup.Provider registries) {
        super.writeData(tag, registries);
        tag.putInt("radius", radius);
    }

    @Override
    public void readData(CompoundTag tag, HolderLookup.Provider registries) {
        super.readData(tag, registries);
        radius = tag.contains("radius", Tag.TAG_ANY_NUMERIC) ? Math.clamp(tag.getInt("radius"), 1, MAX) : 1;
    }

    @Override
    public void writeNetData(RegistryFriendlyByteBuf buffer) {
        super.writeNetData(buffer);
        buffer.writeVarInt(radius);
    }

    @Override
    public void readNetData(RegistryFriendlyByteBuf buffer) {
        super.readNetData(buffer);
        radius = Math.clamp(buffer.readVarInt(), 1, MAX);
    }

    @Override
    public Component getAltTitle() {
        return Component.translatable(KEY + ".title", radius);
    }

    @Override
    public String getButtonText() {
        return "+" + radius;
    }

    @Override
    public void claim(ServerPlayer player, boolean notify) {
        boolean applied = SkyblockSavedData.get(player.serverLevel()).grantQuestRadius(player.getUUID(), radius);
        if (notify) {
            Component message = applied ? getAltTitle() : Component.translatable(KEY + ".saved", radius);
            NetworkHelper.sendTo(player, new NotifyRewardMessage(id, message, Color4I.empty(), disableRewardScreenBlur));
        }
    }
}
