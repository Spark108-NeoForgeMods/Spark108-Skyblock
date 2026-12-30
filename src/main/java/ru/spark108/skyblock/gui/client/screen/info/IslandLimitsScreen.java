package ru.spark108.skyblock.gui.client.screen.info;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.network.handler.SyncIslandLimits.Entry;
import ru.spark108.skyblock.gui.network.handler.SyncIslandLimits.Message;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.protection.IslandAccess;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Objects;

/** Only the server determines the current chunk and usage. */
public final class IslandLimitsScreen extends IslandBlockListScreen<Entry> {
    @Nullable private ChunkPos chunk;

    IslandLimitsScreen(Team team, IslandScreen parent) {
        super(ComponentBuilder.text("protection.limits"), team, parent, Entry::block, 0);
    }

    private static Component label(String key, Object... args) {
        return ComponentBuilder.text("limits." + key, args);
    }

    @Override
    protected void requestPage(int page) {
        SkyBlock.getNetwork().requestIslandLimits(this.teamId, page);
    }

    public void receive(Message message) {
        if (this.accept(message.team(), message.page(), message.total(), message.allowed(), message.entries())) {
            this.chunk = message.chunk();
        }
    }

    @Nullable
    private ChunkPos visibleChunk() {
        if (this.chunk == null || this.minecraft.level == null || this.minecraft.player == null
                || !this.teamId.equals(IslandAccess.islandId(this.minecraft.level.dimension().location()))) return null;
        return Objects.equals(this.chunk, this.minecraft.player.chunkPosition()) ? this.chunk : null;
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        var colors = Ui.theme();
        int left = this.x(10);
        int width = this.xSize - 20;
        int right = left + width;
        int column = Math.min(125, width * 27 / 100);
        int island = right - column;
        int chunk = island - column;
        if (this.loading || !this.allowed || this.total == 0) {
            this.empty(g, this.loading ? label("loading") : !this.allowed
                    ? ComponentBuilder.text("missing_permissions") : label("empty"), !this.loading && !this.allowed);
            return;
        }

        ChunkPos current = this.visibleChunk();
        String location = current == null ? label("away").getString() : label("position", current.x, current.z).getString();
        Ui.right(g, location, left + width / 2, this.y(35), width - width / 2 - 4, colors.muted());
        Ui.text(g, label("block", total).getString(), left + 5, this.y(50), chunk - left - 8, colors.muted());
        Ui.center(g, label("chunk").getString(), chunk, this.y(50), column, colors.muted());
        Ui.center(g, label("island").getString(), island, this.y(50), column, colors.muted());

        int stride = this.stride();
        for (int n = 0; n < this.rows.size(); n++) {
            var row = this.rows.get(n);
            int top = this.y(FIRST_ROW + n * stride);
            int height = stride - 2;
            boolean hovered = mouseX >= left && mouseX < right && mouseY >= top && mouseY < top + height;
            Ui.row(g, left, top, width, height, hovered);
            int middle = top + height / 2;
            row.draw(g, left, middle, chunk - left);
            Entry entry = row.entry();
            this.drawUsage(g, chunk, middle, column, entry.chunkUsed(), entry.chunkLimit(), current != null);
            this.drawUsage(g, island, middle, column, entry.islandUsed(), entry.islandLimit(), true);
        }
    }

    private void drawUsage(GuiGraphics g, int x, int center, int width, int used, int limit, boolean available) {
        var colors = Ui.theme();
        boolean bar = available && used >= 0 && limit > 0;
        int color = limit == 0 || available && limit > 0 && used >= limit ? colors.danger()
                : !available || used < 0 ? colors.muted() : colors.text();
        Ui.center(g, usage(used, limit, available), x + 2, center - (bar ? 6 : 4), width - 4, color);
        if (bar) {
            int length = width - 22;
            int start = x + 11;
            g.fill(start, center + 5, start + length, center + 7, Ui.theme().track());
            int filled = fill(used, limit, length);
            if (filled > 0) g.fill(start, center + 5, start + filled, center + 7, used >= limit ? colors.danger() : colors.accent());
        }
    }

    @Override
    public void renderForeground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        var row = this.hoveredRow(mouseX, mouseY);
        if (row == null) return;
        Entry entry = row.entry();
        boolean nearby = this.visibleChunk() != null;
        var lines = new ArrayList<Component>();
        lines.add(Component.literal(row.name()).withStyle(ChatFormatting.GOLD));
        lines.add(Component.literal(entry.block().toString()).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(label("detail", label("chunk"), usage(entry.chunkUsed(), entry.chunkLimit(), nearby)));
        lines.add(label("detail", label("island"), usage(entry.islandUsed(), entry.islandLimit(), true)));
        if (!nearby) lines.add(label("chunk_hint").copy().withStyle(ChatFormatting.GRAY));
        if (entry.islandUsed() == -1) lines.add(label("counting").copy().withStyle(ChatFormatting.GRAY));
        if (entry.islandUsed() == -2) lines.add(label("unavailable").copy().withStyle(ChatFormatting.RED));
        if (entry.chunkLimit() == 0 || entry.islandLimit() == 0) lines.add(label("forbidden").copy().withStyle(ChatFormatting.RED));
        g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
    }

    static String usage(int used, int limit, boolean available) {
        String count = !available || used == -2 ? "—" : used < 0 ? "…" : Integer.toString(used);
        return count + " / " + (limit < 0 ? "∞" : Integer.toString(limit));
    }

    static int fill(int used, int limit, int width) {
        if (used <= 0 || limit <= 0) return 0;
        return Math.clamp((long) width * used / limit, 1, width);
    }
}
