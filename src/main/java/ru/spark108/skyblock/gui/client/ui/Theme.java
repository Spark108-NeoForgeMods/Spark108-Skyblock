package ru.spark108.skyblock.gui.client.ui;

import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.Locale;

public enum Theme {
    AURORA(0, 0xFF0D1929, 0xFF17293E, 0xFF243E55, 0xFF324B62, 0xFFEDF6FF, 0xFFABC0D5, 0xFF55E6C7, 0xFFFF918D, 0xFF577188),
    SAKURA(1, 0xFFFFF3EA, 0xFFF9E2DC, 0xFFF6D1CA, 0xFFE0BBB4, 0xFF43273A, 0xFF775568, 0xFFAA3158, 0xFFA82824, 0xFFA78D97),
    AMETHYST(2, 0xFF19132B, 0xFF2A2144, 0xFF41325F, 0xFF50406A, 0xFFF9F2FF, 0xFFCAB9E1, 0xFFD4A0FF, 0xFFFF928B, 0xFF76688B);

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.EnumValue<Theme> SELECTED = BUILDER.defineEnum("theme", AURORA);
    private static final ModConfigSpec SPEC = BUILDER.build();

    private final int strip;
    private final int background, surface, hover, line, text, muted, accent, danger, track;

    Theme(int strip, int background, int surface, int hover, int line, int text, int muted, int accent, int danger, int track) {
        this.strip = strip;
        this.background = background;
        this.surface = surface;
        this.hover = hover;
        this.line = line;
        this.text = text;
        this.muted = muted;
        this.accent = accent;
        this.danger = danger;
        this.track = track;
    }

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, SPEC, "spark108_skyblockgui-appearance.toml");
    }

    static Theme current() {
        return SELECTED.get();
    }

    void select() {
        if (current() == this) return;
        SELECTED.set(this);
        SPEC.save();
    }

    Component label() {
        return ComponentBuilder.text("theme." + this.name().toLowerCase(Locale.ROOT));
    }

    public int strip() { return this.strip; }
    public int background() { return this.background; }
    public int surface() { return this.surface; }
    public int hover() { return this.hover; }
    public int line() { return this.line; }
    public int text() { return this.text; }
    public int muted() { return this.muted; }
    public int accent() { return this.accent; }
    public int danger() { return this.danger; }
    public int track() { return this.track; }
}
