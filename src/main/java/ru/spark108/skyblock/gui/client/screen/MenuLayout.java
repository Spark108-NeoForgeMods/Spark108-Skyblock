package ru.spark108.skyblock.gui.client.screen;

/** Scaled GUI pixels. Minecraft's minimum automatic scale leaves 320 by 240 available. */
public record MenuLayout(int width, int height) {

    public static int widthFor(int screenWidth) {
        return Math.clamp(screenWidth - 12, 308, 520);
    }

    public static int heightFor(int screenHeight) {
        return Math.clamp(screenHeight - 8, 232, 268);
    }

    public boolean sidebar() {
        return this.width >= 410;
    }

    public int sidebarWidth() {
        return this.sidebar() ? Math.clamp(this.width / 4 - 10, 92, 112) : 0;
    }

    public int left() {
        return this.sidebar() ? 20 + this.sidebarWidth() : 10;
    }

    public int contentWidth() {
        return this.width - 10 - this.left();
    }

    public int top() {
        return this.sidebar() ? 34 : 51;
    }

    public int bottom() {
        return this.height - 10;
    }
}
