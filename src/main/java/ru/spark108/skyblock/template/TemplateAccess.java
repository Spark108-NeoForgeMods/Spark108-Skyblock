package ru.spark108.skyblock.template;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.spark108.skyblock.data.TemplateData;
import ru.spark108.skyblock.protection.IslandAccess;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/** Server-side access to starting islands. A preview never grants permission to create an island. */
public final class TemplateAccess {
    private static final String PREFIX = "ru.spark108.skyblock.template.";

    private TemplateAccess() {}

    private static Predicate<String> rules(ServerPlayer player) {
        if (player instanceof FakePlayer) return name -> false;
        return rules(IslandAccess.luckPermsLoaded(), IslandAccess.administrator(player),
                node -> IslandAccess.has(player, node));
    }

    static Predicate<String> rules(boolean luckPermsLoaded, boolean administrator, Predicate<String> hasPermission) {
        return name -> !luckPermsLoaded || administrator || hasPermission.test(PREFIX + name.toLowerCase(Locale.ROOT));
    }

    public static boolean canUse(ServerPlayer player, String name) {
        ConfiguredTemplate template = TemplateLoader.getConfiguredTemplate(name);
        return template != null && rules(player).test(template.getName());
    }

    public static List<String> allowedNames(ServerPlayer player) {
        return TemplateLoader.getTemplateNames().stream().filter(rules(player)).toList();
    }

    /** The world saves a copy of the old NBT. Resolve the name against the current catalog. */
    @Nullable
    public static ConfiguredTemplate forCreation(ServerLevel level, ServerPlayer player) {
        ConfiguredTemplate preferred = TemplateData.get(level).getConfiguredTemplate();
        String selected = selectName(allowedNames(player), preferred.getName());
        if (selected == null) return null;
        return TemplateLoader.getConfiguredTemplate(selected);
    }

    @Nullable
    static String selectName(List<String> allowed, String preferred) {
        if (allowed.isEmpty()) return null;
        return allowed.contains(preferred) ? preferred : allowed.getFirst();
    }
}
