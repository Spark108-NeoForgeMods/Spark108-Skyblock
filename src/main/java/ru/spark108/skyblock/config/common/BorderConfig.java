package ru.spark108.skyblock.config.common;

import org.moddingx.libx.annotation.config.RegisterConfig;
import org.moddingx.libx.config.Config;
import org.moddingx.libx.config.validate.IntRange;

@RegisterConfig("borders")
public class BorderConfig {
    public enum Mode { HARD_BORDER, SOFT_BORDER, BUILD_ONLY }

    @Config("Default island radius in blocks. The side length is twice this value.")
    @IntRange(min = 1, max = 29999984)
    public static int defaultRadius = 128;

    @Config("HARD_BORDER shows a wall and restricts movement, SOFT_BORDER returns players, BUILD_ONLY restricts changes.")
    public static Mode borderMode = Mode.HARD_BORDER;

    @Config("Days to allow dismantling beyond a reduced border. Zero disables the grace period.")
    @IntRange(min = 0, max = 365)
    public static int downgradeGracePeriodDays = 7;

    @Config("Distance in blocks to warn about the boundary.")
    @IntRange(min = 0, max = 128)
    public static int warningDistance = 10;
}
