package ru.spark108.skyblock.gui.client.screen.info;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.network.SkyNetwork;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Shared navigation and item rendering for the two server-paged island block lists. */
abstract class IslandBlockListScreen<E> extends IslandPagedScreen {
    protected final UUID teamId;
    private final Function<E, ResourceLocation> blockId;
    private final int extraFooter;
    protected String teamName;
    protected List<Row<E>> rows = List.of();
    protected boolean allowed;

    protected record Row<E>(E entry, String name, ItemStack icon) {
        void draw(GuiGraphics g, int left, int middle, int width) {
            if (!icon.isEmpty()) g.renderItem(icon, left + 4, middle - 8);
            else Ui.icon(g, "kits", left + 4, middle - 8, 16);
            Ui.text(g, name, left + 25, middle - 4, width - 28, Ui.theme().text());
        }
    }

    protected IslandBlockListScreen(Component title, Team team, BaseScreen parent,
                                    Function<E, ResourceLocation> blockId, int extraFooter) {
        super(title, parent, SkyNetwork.BLOCK_ROWS);
        this.teamId = team.getId();
        this.teamName = team.getName();
        this.blockId = blockId;
        this.extraFooter = extraFooter;
    }

    private Row<E> row(E entry) {
        ResourceLocation id = this.blockId.apply(entry);
        return BuiltInRegistries.BLOCK.getOptional(id)
                .map(block -> new Row<>(entry, block.getName().getString(), new ItemStack(block)))
                .orElseGet(() -> new Row<>(entry, id.toString(), ItemStack.EMPTY));
    }

    protected boolean accept(UUID team, int page, int total, boolean allowed, List<E> entries) {
        if (!this.teamId.equals(team) || !this.acceptPage(page, total)) return false;
        if (this.rows.size() != entries.size() || !this.rows.stream().map(Row::entry).toList().equals(entries)) {
            this.rows = entries.stream().map(this::row).toList();
        }
        this.allowed = allowed;
        return true;
    }

    @Override
    public void tick() {
        if (this.minecraft.level == null || this.minecraft.player == null) return;
        Team team = SkyblockSavedData.get(this.minecraft.level).getTeam(this.teamId);
        if (team == null || !PermissionBridge.canView(this.minecraft.player, team)) {
            this.minecraft.setScreen(null);
            return;
        }
        this.teamName = team.getName();
        super.tick();
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        Ui.text(g, this.teamName, this.x(14), this.y(35), (this.xSize - 20) / 2 - 4, Ui.theme().accent());
    }

    protected void empty(GuiGraphics g, Component message, boolean error) {
        int mid = this.y((this.ySize - this.extraFooter) / 2);
        Ui.icon(g, "kits", this.x(this.xSize / 2 - 18), mid - 32, 36);
        Ui.center(g, message.getString(), this.x(10), mid + 12, this.xSize - 20,
                error ? Ui.theme().danger() : Ui.theme().muted());
    }

    protected int stride() {
        return rowStride(this.ySize - this.extraFooter);
    }

    @Nullable
    protected Row<E> hoveredRow(int mouseX, int mouseY) {
        int offset = mouseY - this.y(FIRST_ROW);
        int stride = this.stride();
        if (this.loading || mouseX < this.x(10) || mouseX >= this.x(this.xSize - 10) || offset < 0
                || offset % stride >= stride - 2 || offset / stride >= this.rows.size()) return null;
        return this.rows.get(offset / stride);
    }

    static int rowStride(int height) {
        return (height - FIRST_ROW - 34) / SkyNetwork.BLOCK_ROWS;
    }
}
