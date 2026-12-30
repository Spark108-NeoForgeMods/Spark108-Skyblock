package ru.spark108.skyblock.gui.client.screen.base.list;

import com.mojang.authlib.GameProfile;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.client.GameProfileCache;

import java.util.Collection;
import java.util.Comparator;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public abstract class PlayerListScreen extends SelectableListScreen<GameProfile> {

    protected PlayerListScreen(Component title, Collection<UUID> players, BaseScreen previous) {
        super(title, players.stream().map(GameProfileCache::get).filter(Objects::nonNull)
                .sorted(Comparator.comparing(GameProfile::getName, String.CASE_INSENSITIVE_ORDER)).toList(), previous);
    }

    @Override
    protected Component label(GameProfile value) {
        return Component.literal(value.getName());
    }

    @Override
    protected void renderIcon(GuiGraphics g, GameProfile value, int x, int y) {
        var connection = this.minecraft.getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(value.getId());
        PlayerFaceRenderer.draw(g, info == null ? DefaultPlayerSkin.get(value) : info.getSkin(), x, y, 12);
    }

    @Override
    protected Component tooltip(GameProfile value) {
        Component name = this.label(value);
        return this.minecraft.options.advancedItemTooltips
                ? name.copy().append("\n").append(Component.literal(value.getId().toString()).withStyle(ChatFormatting.GRAY)) : name;
    }

    protected Set<UUID> selectedPlayers() {
        return this.getSelectedValues().stream().map(GameProfile::getId).collect(Collectors.toSet());
    }
}
