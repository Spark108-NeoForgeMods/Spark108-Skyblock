package ru.spark108.skyblock.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import ru.spark108.skyblock.gui.Keybinds;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.TextHelper;
import ru.spark108.skyblock.protection.IslandAccess;

import java.util.List;
import java.util.UUID;

final class IslandNameHud {
    private IslandNameHud() {}

    static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.options.hideGui
                || client.getDebugOverlay().showDebugScreen()) return;

        // The player may be visiting another team. Use the current dimension and the latest snapshot.
        UUID island = IslandAccess.islandId(client.level.dimension().location());
        if (island == null) return;
        var team = SkyblockSavedData.get(client.level).getTeam(island);
        if (team == null || team.isSpawn()) return;

        String title = plainName(team.getName());
        if (title.isBlank()) return;
        UUID player = client.player.getUUID();
        var policy = team.policy();
        int color = roleColor(policy.isOwner(player), team.hasPlayer(player), policy.trusted().contains(player));
        var binding = Keybinds.ALL_TEAMS;
        boolean showHint = !binding.isUnbound() && PermissionBridge.canOpenSettings(player, team);
        Component hint = showHint ? managementHint(binding.getTranslatedKeyMessage()) : Component.empty();

        var font = client.font;
        int available = graphics.guiWidth() - 24;
        int gap = showHint ? 8 : 0;
        int hintWidth = font.width(hint);
        String text = TextHelper.shorten(font, title, nameBudget(available, hintWidth, gap));
        int nameWidth = font.width(text);
        // Keep long modifier combinations and mouse button names readable even at maximum GUI scale.
        boolean wrap = nameWidth + gap + hintWidth > available;
        int lineHeight = font.lineHeight + 2;
        List<FormattedCharSequence> lines = wrap ? font.split(hint, available) : List.of();
        int width = wrap ? Math.max(nameWidth, lines.stream().mapToInt(font::width).max().orElse(0))
                : nameWidth + gap + hintWidth;
        Ui.box(graphics, 6, 6, width + 12, font.lineHeight + 8 + lines.size() * lineHeight, 0xCC202022);
        graphics.drawString(font, text, 12, 10, color, false);
        if (wrap) {
            for (int i = 0; i < lines.size(); i++) {
                graphics.drawString(font, lines.get(i), 12, 10 + (i + 1) * lineHeight, Ui.theme().text(), false);
            }
        } else if (showHint) {
            graphics.drawString(font, hint, 12 + nameWidth + gap, 10, Ui.theme().text(), false);
        }
    }

    static int nameBudget(int available, int hintWidth, int gap) {
        int max = (available + 24) / 3;
        int remaining = available - hintWidth - gap;
        return remaining < 48 ? max : Math.min(max, remaining);
    }

    static Component managementHint(Component key) {
        Component button = Component.literal("[").append(key).append("]").withStyle(ChatFormatting.YELLOW);
        return ComponentBuilder.text("manage_hint", button);
    }

    static String plainName(String name) {
        if (name == null || name.isBlank()) return "";
        return ChatFormatting.stripFormatting(name).replace("§", "").replace('\n', ' ').replace('\r', ' ').strip();
    }

    static int roleColor(boolean owner, boolean member, boolean trusted) {
        if (owner) return 0xFFC789FF;
        if (member) return 0xFF63E680;
        if (trusted) return 0xFFFFA33D;
        return 0xFFFF6262;
    }
}
