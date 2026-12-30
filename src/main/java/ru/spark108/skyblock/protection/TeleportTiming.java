package ru.spark108.skyblock.protection;

import net.luckperms.api.LuckPermsProvider;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import ru.spark108.skyblock.config.common.PermissionsConfig.Teleports;
import ru.spark108.skyblock.data.SkyMeta;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import java.util.regex.Pattern;

/** Effective player teleport timers. Server settings and LuckPerms metadata use seconds. */
public record TeleportTiming(int cooldownTicks, int delayTicks) {
    private static final TeleportTiming IMMEDIATE = new TeleportTiming(0, 0);
    private static final Pattern SECONDS = Pattern.compile("[0-9]+(?:[.][0-9]+)?");

    public static TeleportTiming forPlayer(ServerPlayer player, SkyMeta.TeleportType type) {
        if (IslandAccess.administrator(player)) return IMMEDIATE;
        var defaults = defaults(type);
        return ModList.get().isLoaded("luckperms") ? LuckPerms.apply(player.getUUID(), defaults) : defaults;
    }

    static TeleportTiming defaults(SkyMeta.TeleportType type) {
        int legacy = switch (type) {
            case HOME -> Teleports.Cooldowns.homeCooldown;
            case SPAWN -> Teleports.Cooldowns.spawnCooldown;
            case VISIT -> Teleports.Cooldowns.visitCooldown;
        };
        int cooldown = Teleports.cooldownSeconds == 180 && legacy >= 0 ? legacy : Teleports.cooldownSeconds * 20;
        return new TeleportTiming(cooldown, Teleports.delaySeconds * 20);
    }

    TeleportTiming withMeta(@Nullable String cooldown, @Nullable String delay) {
        return new TeleportTiming(ticks(cooldown, cooldownTicks), ticks(delay, delayTicks));
    }

    private static int ticks(@Nullable String value, int fallback) {
        if (value == null) return fallback;
        String seconds = value.strip();
        if (seconds.length() > 32 || !SECONDS.matcher(seconds).matches()) return fallback;
        try {
            return new BigDecimal(seconds).multiply(BigDecimal.valueOf(20)).setScale(0, RoundingMode.CEILING).intValueExact();
        } catch (ArithmeticException overflow) {
            return fallback;
        }
    }

    // Keep references to the optional API out of the class loaded on servers without LuckPerms.
    private static final class LuckPerms {
        static TeleportTiming apply(UUID player, TeleportTiming defaults) {
            try {
                var user = LuckPermsProvider.get().getUserManager().getUser(player);
                if (user == null) return defaults;
                var meta = user.getCachedData().getMetaData();
                return defaults.withMeta(meta.getMetaValue("ru.spark108.skyblock.teleport.cooldown"),
                        meta.getMetaValue("ru.spark108.skyblock.teleport.delay"));
            } catch (IllegalStateException unavailable) {
                return defaults;
            }
        }
    }
}
