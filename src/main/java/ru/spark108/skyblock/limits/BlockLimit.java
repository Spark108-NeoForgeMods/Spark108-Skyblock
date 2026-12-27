package ru.spark108.skyblock.limits;

/** A negative one disables this scope. Zero prevents any new placement. */
public record BlockLimit(int chunk, int island) {
    public static final BlockLimit NONE = new BlockLimit(-1, -1);

    public BlockLimit {
        if (chunk < -1 || island < -1) throw new IllegalArgumentException("Invalid block limit");
    }
}
