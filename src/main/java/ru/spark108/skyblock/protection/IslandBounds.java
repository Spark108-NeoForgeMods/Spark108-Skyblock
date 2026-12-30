package ru.spark108.skyblock.protection;

import net.minecraft.core.BlockPos;

public record IslandBounds(int x, int z, int radius) {
    public static final int UNLIMITED = -1;
    public static final int MAX_RADIUS = 29_999_984;

    public boolean limited() {
        return radius != UNLIMITED;
    }

    /** WorldEdit's cuboid includes both endpoints. Minecraft's upper build height is exclusive. */
    public record Selection(BlockPos min, BlockPos max) {}

    public Selection selection(int minHeight, int maxHeight) {
        if (radius <= 0 || radius > MAX_RADIUS || maxHeight <= minHeight) {
            throw new IllegalArgumentException("Expected finite build bounds");
        }
        return new Selection(new BlockPos(x - radius, minHeight, z - radius),
                new BlockPos(x + radius - 1, maxHeight - 1, z + radius - 1));
    }

    public boolean contains(double blockX, double blockZ) {
        return !limited() || (blockX >= x - radius && blockX < x + radius
                && blockZ >= z - radius && blockZ < z + radius);
    }

    public boolean contains(BlockPos pos) {
        return contains(pos.getX(), pos.getZ());
    }

    public double clampX(double value) {
        return limited() ? Math.clamp(value, x - radius + 0.5, x + radius - 0.5) : value;
    }

    public double clampZ(double value) {
        return limited() ? Math.clamp(value, z - radius + 0.5, z + radius - 0.5) : value;
    }

    public double distance(double blockX, double blockZ) {
        return radius - Math.max(Math.abs(blockX - x), Math.abs(blockZ - z));
    }

    public static int largest(Iterable<String> values) {
        int result = 0;
        for (String value : values) {
            try {
                int radius = Integer.parseInt(value.trim());
                if (radius == UNLIMITED) return UNLIMITED;
                if (radius > result && radius <= MAX_RADIUS) result = radius;
            } catch (NumberFormatException ignored) {
                // Invalid metadata must never remove the border.
            }
        }
        return result;
    }
}
