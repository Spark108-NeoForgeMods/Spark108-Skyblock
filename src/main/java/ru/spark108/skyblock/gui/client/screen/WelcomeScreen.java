package ru.spark108.skyblock.gui.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import ru.spark108.skyblock.gui.Keybinds;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.welcome.WelcomeRewards.Preview;
import ru.spark108.skyblock.welcome.WelcomeRewards.Slot;
import ru.spark108.skyblock.welcome.WelcomeRewards.Status;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class WelcomeScreen extends BaseScreen {
    private static final int BODY_TOP = 36;
    private static final int LINE = 12;
    private static final int FOOTER = 40;
    private static final int CELL_HEIGHT = 26;
    private static final int CLAIM_WIDTH = 78;

    private final List<String> lines;
    private boolean hasIsland;
    private Preview rewards;
    private final Runnable claim;
    private final Runnable acknowledge;
    private final List<FormattedCharSequence> body = new ArrayList<>();
    private List<FormattedCharSequence> hint;
    private int introRows;
    private int hintHeight;
    private int pageSize;
    private int page;
    private int pages;
    private Button previous;
    private Button next;
    private Button shortcut;
    private boolean accepted;
    private final List<List<Cell>> rewardPages = new ArrayList<>();
    private int rewardPage;
    private int rewardHeight;
    private Component rewardTitle;
    private Component rewardStatus;
    private Button previousRewards;
    private Button nextRewards;
    private boolean claiming;
    private Cell hovered;

    public WelcomeScreen(List<String> lines, boolean hasIsland, Preview rewards, Runnable claim, Runnable acknowledge) {
        super(ComponentBuilder.text("welcome.title"), 380, 200);
        this.lines = List.copyOf(lines);
        this.hasIsland = hasIsland;
        this.rewards = rewards;
        this.claim = claim;
        this.acknowledge = acknowledge;
    }

    public void updateRewards(boolean hasIsland, Preview rewards) {
        this.hasIsland = hasIsland;
        this.rewards = rewards;
        this.claiming = false;
        this.rebuildWidgets();
    }

    @Override
    protected boolean showCloseButton() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void onClose() {
        // BaseScreen also calls this for the inventory key. Only the two explicit buttons confirm.
    }

    private static Component menuHint() {
        var binding = Keybinds.ALL_TEAMS;
        if (binding.isUnbound()) return ComponentBuilder.text("welcome.unbound");
        var key = Component.literal("[").append(binding.getTranslatedKeyMessage()).append("]").withStyle(ChatFormatting.YELLOW);
        return ComponentBuilder.text("welcome.menu", key);
    }

    static int rowsPerPage(int screenHeight, int hintHeight, int rewardHeight, int total) {
        int room = Math.min(screenHeight - 12, 268) - BODY_TOP - 8 - rewardHeight - hintHeight - FOOTER;
        return Math.max(1, Math.min(total, room / LINE));
    }

    @Override
    protected void initContent() {
        this.xSize = Math.min(this.rewards.status() == Status.DISABLED ? 380 : 416, this.width - 12);
        int width = this.xSize - 36;
        this.body.clear();
        this.body.addAll(this.font.split(ComponentBuilder.text(this.hasIsland ? "welcome.member" : "welcome.intro"), width));
        this.introRows = this.body.size();
        for (String line : this.lines) {
            for (String part : line.split("\\R", -1)) {
                if (part.isBlank()) this.body.add(FormattedCharSequence.EMPTY);
                else this.body.addAll(this.font.split(Component.literal(part), width));
            }
        }

        this.hint = this.font.split(menuHint(), this.xSize - 60);
        this.hintHeight = Math.max(30, this.hint.size() * LINE + 12);
        this.layoutRewards();
        this.pageSize = rowsPerPage(this.height, this.hintHeight, this.rewardHeight, this.body.size());
        this.pages = Math.max(1, Math.ceilDiv(this.body.size(), this.pageSize));
        this.page = Math.clamp(this.page, 0, this.pages - 1);
        this.ySize = BODY_TOP + this.pageSize * LINE + 8 + this.rewardHeight + this.hintHeight + FOOTER;
        this.relX = (this.width - this.xSize) / 2;
        this.relY = (this.height - this.ySize) / 2;

        if (this.pages > 1) {
            int y = this.y(5);
            this.previous = this.addRenderableWidget(Ui.button(this.x(this.xSize - 100), y, 18, 18, Component.literal("<"), () -> this.move(-1)));
            this.next = this.addRenderableWidget(Ui.button(this.x(this.xSize - 28), y, 18, 18, Component.literal(">"), () -> this.move(1)));
            this.previous.setTooltip(Tooltip.create(ComponentBuilder.text("limits.previous")));
            this.next.setTooltip(Tooltip.create(ComponentBuilder.text("limits.next")));
            this.move(0);
        }
        if (this.rewardHeight > 0) this.addRewardControls();

        int bottom = this.y(this.ySize - 32);
        int okWidth = (this.xSize - 28) / 3;
        this.addRenderableWidget(Ui.button(this.x(10), bottom, okWidth, 22, ComponentBuilder.button("ok"), () -> this.accept(false)));
        this.shortcut = this.addRenderableWidget(Ui.primary(this.x(18 + okWidth), bottom, this.xSize - 28 - okWidth, 22,
                ComponentBuilder.text(this.hasIsland ? "welcome.home" : "welcome.create"), () -> this.accept(true)));
        this.updateShortcut();
    }

    private boolean canContinue() {
        var player = this.minecraft.player;
        return player != null && (this.hasIsland || PermissionBridge.has(player, PermissionBridge.Node.OPEN)
                && PermissionBridge.has(player, PermissionBridge.Node.CREATE));
    }

    private void updateShortcut() {
        this.shortcut.active = this.canContinue();
        this.shortcut.setTooltip(this.shortcut.active ? null : Tooltip.create(ComponentBuilder.text("missing_permissions")));
    }

    @Override
    public void tick() {
        if (this.shortcut.active != this.canContinue()) this.updateShortcut();
    }

    private void accept(boolean followShortcut) {
        var connection = this.minecraft.getConnection();
        if (this.accepted || this.minecraft.screen != this || connection == null || followShortcut && !this.canContinue()) return;
        this.accepted = true;
        this.acknowledge.run();
        if (followShortcut && !this.hasIsland) {
            CreateTeamScreen.open();
        } else {
            this.minecraft.setScreen(null);
            if (followShortcut) connection.sendCommand("skyblock home");
        }
    }

    private int hintTop() {
        return this.y(this.ySize - FOOTER - this.hintHeight);
    }

    private record Cell(ItemStack icon, String amount, String currency, Component label, int width) {}

    private static Component reward(String key, Object... args) {
        return ComponentBuilder.text("welcome.reward." + key, args);
    }

    private Cell cell(Slot slot) {
        String amount = slot.isCurrency() ? slot.amountText() : Integer.toString(slot.count());
        String currency = slot.isCurrency() ? slot.currency() : "";
        var id = slot.isCurrency() ? null : ResourceLocation.tryParse(slot.item());
        var icon = slot.isCurrency() ? new ItemStack(Items.GOLD_NUGGET)
                : id == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
        Component label = slot.isCurrency() ? Component.literal(amount + " " + currency)
                : icon.isEmpty() ? reward("unknown", slot.item()) : icon.getHoverName().copy().append(" × " + amount);
        if (icon.isEmpty()) icon = new ItemStack(Items.BARRIER);
        int width = Math.clamp(Math.max(this.font.width(amount), this.font.width(currency)) + 27, 35, 108);
        return new Cell(icon, amount, currency, label, width);
    }

    private int cellsWidth() {
        return this.xSize - 20 - CLAIM_WIDTH - 6;
    }

    private int cellsTop() {
        return this.hintTop() - 8 - CELL_HEIGHT;
    }

    private void layoutRewards() {
        this.rewardPages.clear();
        this.rewardHeight = 0;
        var status = this.rewards.status();
        if (status == Status.DISABLED) return;
        this.rewardTitle = reward("title", this.rewards.limit());
        this.rewardStatus = switch (status) {
            case AVAILABLE -> reward("available", this.rewards.remaining());
            case CLOSED -> reward("closed");
            default -> reward(status == Status.RESERVED && this.hasIsland ? "ready" : status.name().toLowerCase(Locale.ROOT),
                    this.rewards.place(), this.rewards.limit());
        };
        boolean stacked = this.font.width(this.rewardTitle) + this.font.width(this.rewardStatus) + 10 > this.xSize - 24;
        this.rewardHeight = CELL_HEIGHT + 12 + LINE * (stacked ? 2 : 1);
        List<Cell> cells = this.rewards.slots().stream().map(this::cell).toList();
        int width = this.cellsWidth();
        if (cells.stream().mapToInt(cell -> cell.width + 4).sum() > width + 4) width -= 44;
        List<Cell> row = new ArrayList<>();
        int used = 0;
        for (Cell cell : cells) {
            if (!row.isEmpty() && used + cell.width > width) {
                this.rewardPages.add(row);
                row = new ArrayList<>();
                used = 0;
            }
            row.add(cell);
            used += cell.width + 4;
        }
        this.rewardPages.add(row);
        this.rewardPage = Math.min(this.rewardPage, this.rewardPages.size() - 1);
    }

    static boolean canClaim(Status status, boolean hasIsland, boolean claiming) {
        return !claiming && hasIsland && (status == Status.RESERVED || status == Status.PENDING);
    }

    private void addRewardControls() {
        int top = this.cellsTop();
        if (this.rewardPages.size() > 1) {
            this.previousRewards = this.addRenderableWidget(Ui.button(this.x(10), top, 18, CELL_HEIGHT,
                    Component.literal("<"), () -> this.moveRewards(-1)));
            this.nextRewards = this.addRenderableWidget(Ui.button(this.x(10 + this.cellsWidth() - 18), top, 18, CELL_HEIGHT,
                    Component.literal(">"), () -> this.moveRewards(1)));
            this.previousRewards.setTooltip(Tooltip.create(ComponentBuilder.text("limits.previous")));
            this.nextRewards.setTooltip(Tooltip.create(ComponentBuilder.text("limits.next")));
            this.moveRewards(0);
        }
        var button = this.addRenderableWidget(Ui.primary(this.x(this.xSize - 10 - CLAIM_WIDTH), top, CLAIM_WIDTH, CELL_HEIGHT,
                reward(this.claiming ? "waiting" : "claim"), () -> {
                    if (!canClaim(this.rewards.status(), this.hasIsland, this.claiming)) return;
                    this.claiming = true;
                    this.rebuildWidgets();
                    this.claim.run();
                }));
        button.active = canClaim(this.rewards.status(), this.hasIsland, this.claiming);
        var message = switch (this.rewards.status()) {
            case RESERVED, AVAILABLE, PENDING -> !this.hasIsland ? reward("condition") : this.rewardStatus;
            default -> this.rewardStatus;
        };
        button.setTooltip(Tooltip.create(this.claiming ? reward("waiting") : message));
    }

    private void moveRewards(int delta) {
        this.rewardPage = Math.clamp(this.rewardPage + delta, 0, this.rewardPages.size() - 1);
        this.previousRewards.active = this.rewardPage > 0;
        this.nextRewards.active = this.rewardPage + 1 < this.rewardPages.size();
    }

    private void renderRewards(GuiGraphics g, int mouseX, int mouseY) {
        int top = this.cellsTop();
        var colors = Ui.theme();
        int header = this.hintTop() - this.rewardHeight;
        int titleWidth = Math.min(this.xSize - 24, this.font.width(this.rewardTitle));
        Ui.text(g, this.rewardTitle.getString(), this.x(12), header, titleWidth, colors.accent());
        int statusTop = top - LINE - 4;
        if (statusTop == header) {
            Ui.right(g, this.rewardStatus.getString(), this.x(22 + titleWidth), statusTop, this.xSize - 34 - titleWidth, colors.text());
        } else {
            Ui.text(g, this.rewardStatus.getString(), this.x(12), statusTop, this.xSize - 24, colors.muted());
        }
        int x = this.x(this.rewardPages.size() > 1 ? 32 : 10);
        for (Cell cell : this.rewardPages.get(this.rewardPage)) {
            boolean hot = mouseX >= x && mouseX < x + cell.width && mouseY >= top && mouseY < top + CELL_HEIGHT;
            Ui.row(g, x, top, cell.width, CELL_HEIGHT, hot);
            if (hot) this.hovered = cell;
            g.renderItem(cell.icon, x + 3, top + 5);
            Ui.text(g, cell.amount, x + 22, top + (cell.currency.isEmpty() ? 9 : 3), cell.width - 25, colors.text());
            if (!cell.currency.isEmpty()) Ui.text(g, cell.currency, x + 22, top + 15, cell.width - 25, colors.accent());
            x += cell.width + 4;
        }
    }

    @Override
    public void renderForeground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (this.hovered == null) return;
        List<Component> details = new ArrayList<>();
        details.add(this.hovered.label);
        details.add(this.rewardStatus);
        if (!this.hasIsland && (this.rewards.status() == Status.AVAILABLE || this.rewards.status() == Status.RESERVED
                || this.rewards.status() == Status.PENDING)) details.add(reward("condition"));
        g.renderComponentTooltip(this.font, details, mouseX, mouseY);
    }

    private void move(int delta) {
        if (this.pages < 2) return;
        this.page = Math.clamp(this.page + delta, 0, this.pages - 1);
        this.previous.active = this.page > 0;
        this.next.active = this.page + 1 < this.pages;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            this.move(keyCode == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (this.rewardPages.size() > 1 && y >= this.cellsTop() && y < this.cellsTop() + CELL_HEIGHT && vertical != 0) {
            this.moveRewards(vertical > 0 ? -1 : 1);
            return true;
        }
        if (this.pages > 1 && vertical != 0) {
            this.move(vertical > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);
        var colors = Ui.theme();
        int start = this.page * this.pageSize;
        for (int i = start; i < Math.min(this.body.size(), start + this.pageSize); i++) {
            int color = i < this.introRows ? colors.accent() : colors.text();
            int gap = start < this.introRows && i >= this.introRows ? 3 : 0;
            g.drawString(this.font, this.body.get(i), this.x(18), this.y(BODY_TOP + (i - start) * LINE + gap), color, false);
        }
        int top = this.hintTop();
        if (this.pages > 1) {
            Ui.center(g, (this.page + 1) + "/" + this.pages, this.x(this.xSize - 80), this.y(10), 50, colors.muted());
        }
        this.hovered = null;
        if (this.rewardHeight > 0) this.renderRewards(g, mouseX, mouseY);
        Ui.row(g, this.x(10), top, this.xSize - 20, this.hintHeight, false);
        Ui.icon(g, "settings", this.x(15), top + (this.hintHeight - 22) / 2, 22);
        int first = top + (this.hintHeight - this.hint.size() * LINE) / 2 + 1;
        for (int i = 0; i < this.hint.size(); i++) {
            g.drawString(this.font, this.hint.get(i), this.x(42), first + i * LINE, colors.text(), false);
        }
    }
}
