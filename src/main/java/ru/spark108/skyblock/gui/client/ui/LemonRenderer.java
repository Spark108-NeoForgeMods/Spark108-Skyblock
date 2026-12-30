package ru.spark108.skyblock.gui.client.ui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.fml.ModList;
import ru.spark108.skyblock.SkyBlock;

import java.awt.Color;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Bind the client-only LemonElementa API once, on the render thread. Its JAR is supplied by the pack. */
final class LemonRenderer {
    private static final String ROOT = "lemoncraft.elementa.shaded.";
    private static final float FONT_SIZE = 10f;
    private static LemonRenderer renderer;
    private static boolean initialized;

    private final MethodHandle matrix;
    private final MethodHandle rectangle;
    private final MethodHandle measure;
    private final MethodHandle draw;
    private final float scale;

    private LemonRenderer() throws ReflectiveOperationException {
        var lookup = MethodHandles.publicLookup();
        var stack = Class.forName(ROOT + "universal.UMatrixStack");
        this.matrix = lookup.unreflectConstructor(stack.getConstructor(PoseStack.class))
                .asType(MethodType.methodType(Object.class, PoseStack.class));
        var rounded = initShaders("components.UIRoundedRectangle");
        var rect = lookup.unreflect(rounded.getClass().getMethod("drawRoundedRectangle", stack,
                float.class, float.class, float.class, float.class, float.class, Color.class)).bindTo(rounded);
        this.rectangle = rect.asType(rect.type().changeParameterType(0, Object.class));

        initShaders("font.FontRenderer");
        var font = Class.forName(ROOT + "elementa.font.DefaultFonts")
                .getMethod("getMINECRAFT_RUS_FONT_RENDERER").invoke(null);
        var provider = Class.forName(ROOT + "elementa.font.FontProvider");
        this.measure = lookup.unreflect(provider.getMethod("getStringWidth", String.class, float.class)).bindTo(font);
        var paint = lookup.unreflect(provider.getMethod("drawString", stack, String.class, Color.class,
                float.class, float.class, float.class, float.class, boolean.class, Color.class)).bindTo(font);
        this.draw = paint.asType(paint.type().changeParameterType(0, Object.class));
        float height = (float) provider.getMethod("getBaseLineHeight").invoke(font)
                + (float) provider.getMethod("getBelowLineHeight").invoke(font);
        this.scale = Math.min(1f, 9f / Math.max(1f, height));
    }

    private static Object initShaders(String name) throws ReflectiveOperationException {
        var type = Class.forName(ROOT + "elementa." + name);
        var companion = type.getField("Companion").get(null);
        companion.getClass().getMethod("initShaders").invoke(companion);
        return companion;
    }

    static LemonRenderer get() {
        if (!initialized) {
            initialized = true;
            if (ModList.get().isLoaded("lemonelementa")) {
                try {
                    renderer = new LemonRenderer();
                    SkyBlock.getLogger().info("SkyBlock GUI: LemonElementa / MinecraftRus");
                } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
                    disable(error);
                }
            }
        }
        return renderer;
    }

    private static void disable(Throwable error) {
        if (error instanceof Error fatal && !(error instanceof LinkageError)) throw fatal;
        renderer = null;
        SkyBlock.getLogger().warn("LemonElementa unavailable, using Minecraft GUI renderer", error);
    }

    boolean rounded(GuiGraphics g, int x, int y, int width, int height, float radius, int color) {
        try {
            Object stack = this.matrix.invokeExact(g.pose());
            this.rectangle.invokeExact(stack, (float) x, (float) y, (float) (x + width), (float) (y + height),
                    radius, new Color(color, true));
            return true;
        } catch (Throwable error) {
            disable(error);
            return false;
        }
    }

    boolean text(GuiGraphics g, String value, int x, int y, int width, int color, float align) {
        // MinecraftRus does not contain every glyph of the Unicode fallback font.
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 32 || c > 0x4FF || c == '§') return false;
        }
        try {
            float length = (float) this.measure.invokeExact(value, FONT_SIZE) * this.scale;
            if (length <= 0 || length > width) return false;
            Object stack = this.matrix.invokeExact(g.pose());
            this.draw.invokeExact(stack, value, new Color(color, true),
                    x + Math.round((width - length) * align) * 1f, y + 2f * this.scale,
                    FONT_SIZE, this.scale, false, Color.BLACK);
            return true;
        } catch (Throwable error) {
            disable(error);
            return false;
        }
    }
}
