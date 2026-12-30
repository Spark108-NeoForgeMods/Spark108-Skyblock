package ru.spark108.skyblock.gui.client.ui;

import com.mojang.math.Axis;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.TextHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.function.BooleanSupplier;

public final class Ui {
    private static final ResourceLocation ISLANDS = ResourceLocation.fromNamespaceAndPath(SkyBlock.MOD_ID, "textures/gui/islands.png");
    private static final int HEADER_ART_WIDTH = 78;

    private Ui() {}

    public static Theme theme() {
        return Theme.current();
    }

    /** One square atlas. Leave a small gutter between the three landscape strips. */
    public static void landscape(GuiGraphics g, int x, int y, int width, int height) {
        landscape(g, theme(), x, y, width, height);
    }

    private static void landscape(GuiGraphics g, Theme option, int x, int y, int width, int height) {
        g.blit(ISLANDS, x, y, width, height, 0, option.strip() * 418 + 3, 1254, 412, 1254, 1254);
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        box(g, x - 2, y + 1, w + 4, h + 2, 0x48000000);
        box(g, x, y, w, h, theme().line());
        box(g, x + 1, y + 1, w - 2, h - 2, theme().background());
    }

    public static void header(GuiGraphics g, Font font, Component title, int x, int y, int width, boolean palette) {
        Theme t = theme();
        int art = x + width - HEADER_ART_WIDTH - 2;
        landscape(g, art, y + 2, HEADER_ART_WIDTH, 22);
        g.pose().pushPose();
        g.pose().translate(art, y + 24, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(-90));
        g.fillGradient(0, 0, 22, 38, t.background(), t.background() & 0xFFFFFF);
        g.pose().popPose();
        g.fill(x + 2, y + 24, x + width - 2, y + 25, t.line());
        g.fill(x + 10, y + 8, x + 12, y + 18, t.accent());
        int max = art - x - 17 - (palette ? 29 : 0);
        g.drawString(font, TextHelper.shorten(font, title.getString(), max), x + 17, y + 9, t.text(), false);
    }

    public static Button palette(int x, int y, Runnable open) {
        Component label = ComponentBuilder.text("themes");
        Button button = new Button(x, y, 22, 18, label, b -> open.run(), narration -> narration.get()) {
            @Override
            public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                int left = this.getX(), top = this.getY();
                box(g, left, top, 22, 18, this.isHoveredOrFocused() ? theme().accent() : theme().line());
                box(g, left + 1, top + 1, 20, 16, theme().surface());
                box(g, left + 4, top + 4, 6, 6, Theme.AURORA.accent());
                box(g, left + 12, top + 4, 6, 6, Theme.AMETHYST.accent());
                box(g, left + 8, top + 9, 6, 6, Theme.SAKURA.accent());
            }
        };
        button.setTooltip(Tooltip.create(label));
        return button;
    }

    public static Button themePreview(int x, int y, Theme option, Runnable close) {
        return new Button(x, y, 288, 42, option.label(), b -> {
            option.select();
            close.run();
        }, narration -> narration.get()) {
            @Override
            public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                boolean chosen = option == theme();
                int edge = this.isHoveredOrFocused() ? theme().text() : chosen ? theme().accent() : theme().line();
                int left = this.getX(), top = this.getY();
                box(g, left, top, 288, 42, edge);
                box(g, left + 1, top + 1, 286, 40, option.background());
                landscape(g, option, left + 2, top + 2, 114, 38);
                g.drawString(Minecraft.getInstance().font, this.getMessage(), left + 126, top + 11, option.text(), false);
                box(g, left + 126, top + 26, 22, 5, option.accent());
                box(g, left + 151, top + 26, 22, 5, option.track());
                box(g, left + 176, top + 26, 22, 5, option.surface());
                if (chosen) {
                    box(g, left + 266, top + 15, 12, 12, option.accent());
                    box(g, left + 269, top + 18, 6, 6, option.background());
                }
            }
        };
    }

    // One-pixel steps stay sharp at integer GUI scales.
    public static void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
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

    private enum Kind { ACTION, TAB, SEGMENT, TOGGLE }

    private static final class Control extends Button {
        private final Kind kind;
        private final BooleanSupplier selected;

        private Control(Builder builder, Kind kind, BooleanSupplier selected) {
            super(builder);
            this.kind = kind;
            this.selected = selected;
        }

        @Override
        public void onPress() {
            if ((this.kind == Kind.TAB || this.kind == Kind.SEGMENT) && this.selected.getAsBoolean()) return;
            super.onPress();
        }

        @Override
        protected MutableComponent createNarrationMessage() {
            MutableComponent narration = super.createNarrationMessage();
            if (this.kind != Kind.ACTION) {
                narration.append(", ").append(ComponentBuilder.text(this.selected.getAsBoolean() ? "protection.on" : "protection.off"));
            }
            return narration;
        }

        @Override
        public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Theme t = theme();
            Font font = Minecraft.getInstance().font;
            int x = this.getX(), y = this.getY(), w = this.getWidth(), h = this.getHeight();
            int baseline = y + (h - 8) / 2;
            boolean highlight = this.active && this.isHoveredOrFocused();
            boolean on = this.selected.getAsBoolean();
            int ink = this.active ? t.text() : t.muted();
            switch (this.kind) {
                case TOGGLE -> {
                    row(g, x, y, w, h, highlight);
                    String label = TextHelper.shorten(font, this.getMessage().getString(), w - 44);
                    g.drawString(font, label, x + 7, baseline, ink, false);
                    int left = x + w - 30, top = y + (h - 12) / 2;
                    int track = on ? t.accent() : t.track();
                    g.fill(left + 3, top, left + 21, top + 12, track);
                    g.fill(left + 1, top + 1, left + 23, top + 11, track);
                    g.fill(left, top + 3, left + 24, top + 9, track);
                    box(g, left + (on ? 14 : 2), top + 2, 8, 8, on ? t.background() : 0xFFFFFFFF);
                    if (on) g.fill(left + 6, top + 4, left + 7, top + 8, t.background());
                }
                case TAB -> {
                    if (highlight || on) box(g, x, y, w, h, highlight ? t.hover() : t.surface());
                    g.fill(x, y + h - (on ? 2 : 1), x + w, y + h, on ? t.accent() : t.line());
                    ink = on ? t.accent() : ink;
                }
                case SEGMENT -> {
                    box(g, x, y, w, h, on ? t.accent() : highlight ? t.hover() : t.surface());
                    if (on) ink = t.background();
                }
                case ACTION -> {
                    box(g, x, y, w, h, highlight ? t.accent() : t.line());
                    box(g, x + 1, y + 1, w - 2, h - 2, highlight ? t.hover() : this.active ? t.surface() : t.background());
                }
            }
            if (this.kind != Kind.TOGGLE) {
                if (font.width(this.getMessage()) > w - 4) {
                    this.renderScrollingString(g, font, 2, ink);
                } else {
                    g.drawString(font, this.getMessage(), x + (w - font.width(this.getMessage())) / 2, baseline, ink, false);
                }
            }
            if (this.isFocused() && this.active) g.renderOutline(x, y, w, h, t.text());
        }
    }
}
