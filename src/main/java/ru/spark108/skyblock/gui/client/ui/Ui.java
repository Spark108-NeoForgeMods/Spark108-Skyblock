package ru.spark108.skyblock.gui.client.ui;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.TextHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

public final class Ui {
    private static final Map<String, ResourceLocation> ICONS = new HashMap<>();

    private Ui() {}

    public static LemonColors theme() {
        return LemonColors.INSTANCE;
    }

    public static void icon(GuiGraphics g, String name, int x, int y, int size) {
        ResourceLocation texture = ICONS.computeIfAbsent(name, key ->
                ResourceLocation.fromNamespaceAndPath(SkyBlock.MOD_ID, "textures/gui/lemon/" + key + ".png"));
        g.blit(texture, x, y, size, size, 0, 0, 300, 300, 300, 300);
    }

    public static void text(GuiGraphics g, String value, int x, int y, int width, int color) {
        aligned(g, value, x, y, width, color, 0f);
    }

    public static void center(GuiGraphics g, String value, int x, int y, int width, int color) {
        aligned(g, value, x, y, width, color, 0.5f);
    }

    public static void right(GuiGraphics g, String value, int x, int y, int width, int color) {
        aligned(g, value, x, y, width, color, 1f);
    }

    private static void aligned(GuiGraphics g, String value, int x, int y, int width, int color, float align) {
        if (width <= 0 || value.isEmpty()) return;
        var renderer = LemonRenderer.get();
        if (renderer != null && renderer.text(g, value, x, y, width, color, align)) return;
        var font = Minecraft.getInstance().font;
        String display = TextHelper.shorten(font, value, width);
        g.drawString(font, display, x + Math.round((width - font.width(display)) * align), y, color, false);
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        rounded(g, x - 2, y + 2, w + 4, h + 2, 8, 0x58000000);
        rounded(g, x, y, w, h, 7, 0xFF454548);
        rounded(g, x + 1, y + 1, w - 2, h - 2, 6, theme().background());
        g.fillGradient(x + 2, y + 6, x + w - 2, y + h - 5, 0x13FFFFFF, 0x13000000);
    }

    public static void header(GuiGraphics g, Component title, int x, int y, int width) {
        int mid = x + width / 2;
        // A warm band behind the centered wordmark, like the Lemon kit and player lists.
        for (int i = 0; i < 16; i++) {
            int half = (16 - i) * width / 48;
            g.fillGradient(mid - half, y + 1, mid + half, y + 27, 0x00FFBD23, 0x07FFBD23);
        }
        g.fill(x + 2, y + 27, x + width - 2, y + 28, 0x25FFFFFF);
        icon(g, "spawn", mid - 42, y + 2, 23);
        g.pose().pushPose();
        g.pose().translate(mid - 15, y + 8, 0);
        g.pose().scale(1.25f, 1.25f, 1);
        var font = Minecraft.getInstance().font;
        g.drawString(font, "SkyBlock", 0, 1, 0xFF9A520B, false);
        g.drawString(font, "SkyBlock", 0, 0, theme().accent(), false);
        g.pose().popPose();
        text(g, title.getString(), x + 11, y + 10, width / 2 - 60, theme().text());
    }

    public static Button close(int x, int y, Runnable click) {
        Component label = ComponentBuilder.text("close");
        Button button = new Button(x, y, 22, 18, label, b -> click.run(), narration -> narration.get()) {
            @Override
            public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                box(g, this.getX(), this.getY(), 22, 18, this.isHoveredOrFocused() ? 0xFF8A433B : theme().line());
                icon(g, "exit", this.getX() + 1, this.getY() - 1, 20);
            }
        };
        button.setTooltip(Tooltip.create(label));
        return button;
    }

    public static void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        rounded(g, x, y, w, h, 4, color);
    }

    private static void rounded(GuiGraphics g, int x, int y, int w, int h, float radius, int color) {
        if (w <= 0 || h <= 0) return;
        var renderer = LemonRenderer.get();
        float r = Math.min(radius, Math.min(w, h) / 2f);
        if (renderer != null && renderer.rounded(g, x, y, w, h, r, color)) return;
        if (w < 3 || h < 3) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    public static Button primary(int x, int y, int w, int h, Component text, Runnable click) {
        return new Control(Button.builder(text, b -> click.run()).bounds(x, y, w, h), Kind.PRIMARY, () -> false);
    }

    public static Button danger(int x, int y, int w, int h, Component text, Runnable click) {
        return new Control(Button.builder(text, b -> click.run()).bounds(x, y, w, h), Kind.DANGER, () -> false);
    }

    public static Button navigation(int x, int y, int w, int h, Component text, String image, boolean active, Runnable click) {
        var button = new Control(Button.builder(text, b -> click.run()).bounds(x, y, w, h), Kind.NAV, () -> active);
        button.image = image;
        return button;
    }

    public static void row(GuiGraphics g, int x, int y, int w, int h, boolean hovered) {
        box(g, x, y, w, h, hovered ? theme().hover() : theme().surface());
    }

    public static Button button(Button.Builder builder) {
        return new Control(builder, Kind.ACTION, () -> false);
    }

    public static Button button(int x, int y, int w, int h, Component text, Runnable click) {
        return Button.builder(text, b -> click.run()).bounds(x, y, w, h).build(Ui::button);
    }

    public static Button tab(int x, int y, int w, int h, Component text, boolean selected, Runnable click) {
        return new Control(Button.builder(text, b -> click.run()).bounds(x, y, w, h), Kind.TAB, () -> selected);
    }

    public static Button segment(int x, int y, int w, int h, Component text, boolean selected, Runnable click) {
        return segment(x, y, w, h, text, () -> selected, click);
    }

    public static Button segment(int x, int y, int w, int h, Component text, BooleanSupplier selected, Runnable click) {
        return new Control(Button.builder(text, b -> click.run()).bounds(x, y, w, h), Kind.SEGMENT, selected);
    }

    public static Button toggle(int x, int y, int w, int h, Component text, boolean value, Runnable click) {
        return toggle(x, y, w, h, text, () -> value, click);
    }

    public static Button toggle(int x, int y, int w, int h, Component text, BooleanSupplier value, Runnable click) {
        return new Control(Button.builder(text, b -> click.run()).bounds(x, y, w, h), Kind.TOGGLE, value);
    }

    private enum Kind { ACTION, PRIMARY, DANGER, TAB, NAV, SEGMENT, TOGGLE }

    private static final class Control extends Button {
        private final Kind kind;
        private String image;
        private final BooleanSupplier selected;

        private Control(Builder builder, Kind kind, BooleanSupplier selected) {
            super(builder);
            this.kind = kind;
            this.selected = selected;
        }

        @Override
        public void onPress() {
            if ((this.kind == Kind.TAB || this.kind == Kind.NAV || this.kind == Kind.SEGMENT) && this.selected.getAsBoolean()) return;
            super.onPress();
        }

        @Override
        protected MutableComponent createNarrationMessage() {
            MutableComponent narration = super.createNarrationMessage();
            if (this.kind == Kind.TOGGLE || this.kind == Kind.TAB || this.kind == Kind.NAV || this.kind == Kind.SEGMENT) {
                narration.append(", ").append(ComponentBuilder.text(this.selected.getAsBoolean() ? "protection.on" : "protection.off"));
            }
            return narration;
        }

        @Override
        public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            var t = theme();
            int x = this.getX(), y = this.getY(), w = this.getWidth(), h = this.getHeight();
            int baseline = y + (h - 8) / 2;
            boolean hot = this.active && this.isHoveredOrFocused();
            boolean on = this.selected.getAsBoolean();
            int ink = this.active ? t.text() : 0xFF929298;
            String value = this.getMessage().getString();
            switch (this.kind) {
                case TOGGLE -> {
                    row(g, x, y, w, h, hot);
                    text(g, value, x + 7, baseline, w - 44, ink);
                    int left = x + w - 31, top = y + (h - 12) / 2;
                    rounded(g, left, top, 24, 12, 6, on ? t.accent() : t.track());
                    rounded(g, left + (on ? 14 : 2), top + 2, 8, 8, 4, on ? t.background() : 0xFFFFFFFF);
                }
                case NAV -> {
                    int size = Math.min(h - 6, 25);
                    box(g, x, y, w, h, on ? 0xFF514530 : hot ? t.hover() : t.surface());
                    if (on) box(g, x, y + 5, 3, h - 10, t.accent());
                    icon(g, this.image, x + 6, y + (h - size) / 2, size);
                    text(g, value, x + size + 10, baseline, w - size - 13, on ? t.accent() : ink);
                }
                case TAB -> {
                    if (hot || on) box(g, x, y, w, h, hot ? t.hover() : t.surface());
                    g.fill(x, y + h - (on ? 2 : 1), x + w, y + h, on ? t.accent() : t.line());
                    if (on) ink = t.accent();
                }
                case SEGMENT, PRIMARY -> {
                    boolean selected = this.kind == Kind.PRIMARY ? this.active : on;
                    box(g, x, y, w, h, selected ? (hot ? 0xFFFFE588 : t.accent()) : hot ? t.hover() : t.surface());
                    if (selected) ink = t.background();
                }
                case ACTION, DANGER -> {
                    boolean danger = this.kind == Kind.DANGER && this.active;
                    box(g, x, y, w, h, danger ? (hot ? 0xFF833F3B : 0xFF4F3031)
                            : hot ? t.hover() : this.active ? 0xFF3F3F43 : t.surface());
                    if (danger) ink = hot ? t.text() : t.danger();
                }
            }
            if (this.kind != Kind.TOGGLE && this.kind != Kind.NAV) {
                var font = Minecraft.getInstance().font;
                if (hot && font.width(this.getMessage()) > w - 6) this.renderScrollingString(g, font, 3, ink);
                else center(g, value, x + 3, baseline, w - 6, ink);
            }
            if (this.isFocused() && this.active && Minecraft.getInstance().getLastInputType().isKeyboard()) {
                g.renderOutline(x, y, w, h, t.text());
            }
        }
    }
}
