package ru.spark108.skyblock.config.common;

import org.moddingx.libx.annotation.config.RegisterConfig;
import org.moddingx.libx.config.Config;

@RegisterConfig(value = "client", client = true)
public class ClientConfig {

    @Config("Should the experimental warning pop up on every new world creation? No, I don't think so, but you can re-enable it.")
    public static boolean disableExperimentalWarning = true;

    @Config("This disables the \"Customize\" button when the main spawn island is configured")
    public static boolean removeCustomizeButton = true;

    @Config
    public static boolean allowAprilFools = true;
}
