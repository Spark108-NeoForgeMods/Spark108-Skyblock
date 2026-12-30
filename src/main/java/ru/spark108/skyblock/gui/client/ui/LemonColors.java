package ru.spark108.skyblock.gui.client.ui;

/** Common Lemon menu colors, in ARGB. */
public record LemonColors(int background, int surface, int hover, int line, int text,
                          int muted, int accent, int danger, int track) {
    static final LemonColors INSTANCE = new LemonColors(
            0xFF202022, 0xFF333335, 0xFF49494C, 0xFF515154, 0xFFF9F8F3,
            0xFFBDBDC3, 0xFFFFD34B, 0xFFFF9086, 0xFF62626A);
}
