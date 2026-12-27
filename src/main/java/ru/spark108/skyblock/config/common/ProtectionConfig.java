package ru.spark108.skyblock.config.common;

import org.moddingx.libx.annotation.config.RegisterConfig;
import org.moddingx.libx.config.Config;

import java.util.List;

@RegisterConfig("protection")
public class ProtectionConfig {
    @Config("Apply access rules on private team dimensions. Build limits are configured separately.")
    public static boolean enabled = true;

    @Config("Allow island owners to change their island flags.")
    public static boolean allowOwnerCustomization = true;

    @Config("Enabled rules for new islands. See README for the available keys.")
    public static List<String> defaults = List.of("hostile_spawns", "peaceful_spawns", "trusted_pickup", "trusted_drop");
}
