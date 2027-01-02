package ru.spark108.skyblock.gui.client.screen.info;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.client.screen.notification.YouSureScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.protection.IslandExpansion;
import ru.spark108.skyblock.protection.IslandExpansion.Offer;
import ru.spark108.skyblock.protection.IslandExpansion.Page;
import ru.spark108.skyblock.protection.IslandExpansion.Status;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** A selected price stays fixed through confirmation. A timeout only reloads the shop, never retries a debit. */
public final class IslandExpansionScreen extends IslandPagedScreen {
    private final UUID teamId;
    private final Button[] buttons = new Button[IslandExpansion.PAGE_SIZE];
    private String name;
    @Nullable private Page data;
    private int waitTicks;
    private boolean paying;

    IslandExpansionScreen(Team team, IslandScreen parent) {
        super(label("title"), parent, IslandExpansion.PAGE_SIZE);
        this.teamId = team.getId();
        this.name = team.getName();
    }

    private static Component label(String key, Object... args) {
        return ComponentBuilder.text("expansion." + key, args);
    }

    private static Component status(Status status) {
        return label(status.name().toLowerCase(Locale.ROOT));
    }

    static String amount(double value, String language) {
        if (!Double.isFinite(value)) return "—";
        String display = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
        return language.startsWith("ru_") ? display.replace('.', ',') : display;
    }

    private String money(double value, Offer offer) {
        return amount(value, this.minecraft.getLanguageManager().getSelected()) + " " + offer.currency();
    }

    static int stride(int height) {
        return (height - FIRST_ROW - 34) / IslandExpansion.PAGE_SIZE;
    }

    private int buttonWidth() {
        return Math.min(100, (this.xSize - 20) / 4);
    }

    @Override
    protected void initContent() {
        super.initContent();
        int step = stride(this.ySize);
        for (int n = 0; n < this.buttons.length; n++) {
            int slot = n;
            this.buttons[n] = this.addRenderableWidget(Ui.button(this.x(this.xSize - this.buttonWidth() - 10),
                    this.y(FIRST_ROW + n * step), this.buttonWidth(), step - 3, label("choose"), () -> this.confirm(slot)));
            this.buttons[n].visible = false;
        }
    }

    private void waitForPage(boolean paying) {
        this.paying = paying;
        this.loading = true;
        this.waitTicks = 100;
        for (var button : this.buttons) if (button != null) button.visible = false;
    }

    @Override
    protected void requestPage(int page) {
        this.waitForPage(false);
        SkyBlock.getNetwork().requestExpansionOffers(this.teamId, page);
    }

    public void receive(Page page) {
        if (!this.teamId.equals(page.team()) || !this.acceptPage(page.page(), page.total())) return;
        this.data = page;
        this.paying = false;
        this.waitTicks = 0;
        for (int n = 0; n < this.buttons.length; n++) {
            var button = this.buttons[n];
            button.visible = n < page.offers().size();
            if (!button.visible) continue;
            var row = page.offers().get(n);
            button.active = row.status() == Status.READY;
            button.setMessage(label(button.active ? "choose" : row.status() == Status.INSUFFICIENT ? "short" : "disabled"));
            button.setTooltip(Tooltip.create(button.active ? label("review") : status(row.status())));
        }
    }

    @Override
    public void tick() {
        if (this.minecraft.level == null || this.minecraft.player == null) return;
        var team = SkyblockSavedData.get(this.minecraft.level).getTeam(this.teamId);
        if (team == null || !team.policy().isOwner(this.minecraft.player.getUUID())
                || !PermissionBridge.canView(this.minecraft.player, team)) {
            this.minecraft.setScreen(null);
            return;
        }
        this.name = team.getName();
        // Do not invalidate the quoted offers every second while the owner chooses.
        if (this.loading && this.waitTicks > 0 && --this.waitTicks == 0) this.request();
    }

    private void confirm(int slot) {
        Page page = this.data;
        if (this.loading || page == null || slot >= page.offers().size()) return;
        var offer = page.offers().get(slot);
        if (offer.status() != Status.READY) return;
        int next = page.radius() + offer.radius();
        this.minecraft.pushGuiLayer(new YouSureScreen(this, List.of(
                label("question", this.name, offer.radius()),
                label("change", page.radius(), next),
                label("size", 2 * next, 2 * next),
                label("debit", this.money(offer.price(), offer)),
                label("balance", this.money(offer.balance(), offer)),
                label("bound")
        ), () -> {
            this.minecraft.popGuiLayer();
            if (this.loading || this.data != page) return;
            this.waitForPage(true);
            SkyBlock.getNetwork().purchaseExpansion(this.teamId, page.page(), page.token(), slot);
        }));
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        var colors = Ui.theme();
        int left = this.x(10);
        int width = this.xSize - 20;
        if (this.loading || this.data == null || this.data.offers().isEmpty()) {
            var message = this.loading || this.data == null ? label(this.paying ? "paying" : "loading")
                    : this.data.status() == Status.LIMIT ? label("at_limit", this.data.radius()) : status(this.data.status());
            int mid = this.y(this.ySize / 2);
            Ui.icon(g, "home", this.x(this.xSize / 2 - 18), mid - 32, 36);
            Ui.center(g, message.getString(), left, mid + 12, width, this.loading ? colors.muted() : colors.text());
            return;
        }

        Page page = this.data;
        Ui.text(g, this.name, left + 4, this.y(35), width / 3 - 6, colors.accent());
        Ui.right(g, label("summary", page.radius(), page.bonus()).getString(),
                left + width / 3, this.y(35), width - width / 3 - 4, colors.text());
        var message = page.status() == Status.BOUGHT ? label("bought", page.radius()) : status(page.status());
        int ink = page.status() == Status.BOUGHT ? colors.accent() : page.status() == Status.READY ? colors.muted() : colors.danger();
        Ui.text(g, message.getString(), left + 4, this.y(50), width - 8, ink);

        int step = stride(this.ySize);
        int body = width - this.buttonWidth() - 4;
        int split = body * 42 / 100;
        for (int n = 0; n < page.offers().size(); n++) {
            var offer = page.offers().get(n);
            int top = this.y(FIRST_ROW + n * step);
            int center = top + (step - 3) / 2;
            boolean hovered = mouseX >= left && mouseX < left + body && mouseY >= top && mouseY < top + step - 3;
            Ui.row(g, left, top, body, step - 3, hovered);
            int next = page.radius() + offer.radius();
            boolean overLimit = offer.status() == Status.LIMIT;
            Ui.text(g, label("plus", offer.radius()).getString(), left + 7, center - 10, split - 10,
                    overLimit ? colors.muted() : colors.accent());
            String size = overLimit ? label("over_limit").getString() : next * 2 + " × " + next * 2;
            Ui.text(g, size, left + 7, center + 2, split - 10, overLimit ? colors.danger() : colors.muted());
            Ui.right(g, this.money(offer.price(), offer), left + split, center - 10, body - split - 7, colors.text());
            String note = Double.isFinite(offer.balance()) ? label("balance", amount(offer.balance(),
                    this.minecraft.getLanguageManager().getSelected())).getString() : status(offer.status()).getString();
            Ui.right(g, note, left + split, center + 2, body - split - 7,
                    offer.status() == Status.READY ? colors.muted() : colors.danger());
        }
    }

    @Override
    public void renderForeground(@Nonnull GuiGraphics g, int x, int y, float partialTick) {
        if (this.loading || this.data == null || x < this.x(10) || x >= this.x(this.xSize - this.buttonWidth() - 14)) return;
        int offset = y - this.y(FIRST_ROW);
        int step = stride(this.ySize);
        if (offset < 0 || offset % step >= step - 3 || offset / step >= this.data.offers().size()) return;
        var row = this.data.offers().get(offset / step);
        var lines = new ArrayList<Component>();
        if (row.status() != Status.LIMIT) {
            lines.add(label("change", this.data.radius(), this.data.radius() + row.radius()));
            lines.add(label("debit", this.money(row.price(), row)));
            if (Double.isFinite(row.balance())) lines.add(label("balance", this.money(row.balance(), row)));
        }
        if (row.status() != Status.READY) lines.add(status(row.status()).copy().withStyle(ChatFormatting.RED));
        g.renderComponentTooltip(this.font, lines, x, y);
    }
}
