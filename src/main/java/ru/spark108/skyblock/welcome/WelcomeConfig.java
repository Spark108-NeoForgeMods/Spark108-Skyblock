package ru.spark108.skyblock.welcome;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import ru.spark108.core.ConfigManager;
import ru.spark108.core.ConfigurationSection;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.welcome.WelcomeRewards.Entry;
import ru.spark108.skyblock.welcome.WelcomeRewards.Slot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Core holds the configuration and the protected, server-wide roster outside world saves. */
public final class WelcomeConfig {
    private static final String MOD = "skyblock";
    private static final String ROSTER = "first_players";
    private static final List<String> DEFAULT_LINES = List.of(
            "Развивайте остров в собственном мире. Приглашайте друзей и стройте вместе.",
            "Вернуться домой можно командой /is home, а открыть это окно снова — /is welcome.");
    private static ConfigurationSection settings;
    private static ConfigurationSection roster;

    private WelcomeConfig() {}

    public static void register(MinecraftServer server) {
        settings = ConfigManager.get(MOD);
        if (settings == null) {
            var section = new ConfigurationSection(MOD)
                    .describe("SkyBlock", "Приветствие и награды первым игрокам сервера.")
                    .add("welcomeLines", DEFAULT_LINES, "Текст приветствия",
                            "Одна строка на абзац. Заголовок, подсказку клавиши и кнопки добавляет интерфейс.")
                    .add("firstPlayerLimit", 5, "Число награждаемых игроков",
                            "Первые уникальные игроки по порядку входа. Ноль прекращает регистрацию новых участников.")
                    .add("firstPlayerRewards", List.of(Map.of("currency", "coins", "amount", 500),
                            Map.of("item", "minecraft:diamond", "count", 3)), "Награда каждому игроку",
                            "Для валюты укажите currency и amount, для предмета — item и count.");
            ConfigManager.register(section);
            settings = section;
        }
        try {
            roster = ConfigManager.get(MOD, ROSTER);
            if (roster == null) {
                var section = new ConfigurationSection(MOD, ROSTER)
                        .describe("Первые игроки SkyBlock", "Общий список сервера. Смена мира не сбрасывает выдачу.")
                        .add("enrollmentOpen", clean(server.getWorldPath(LevelResource.PLAYER_DATA_DIR)),
                                "Регистрация участников", "При первой установке на непустой мир регистрация закрыта.")
                        .add("players", List.of(), "Участники по порядку входа",
                                "UUID, имя и прогресс выдачи. Для нового набора вручную очистите список и включите регистрацию.");
                ConfigManager.register(section, true);
                roster = section;
            }
        } catch (IOException | RuntimeException error) {
            roster = null;
            SkyBlock.getLogger().error("Cannot open the first-player ledger. Rewards are disabled to prevent duplicates.", error);
        }
    }

    static boolean clean(Path playerData) throws IOException {
        if (Files.notExists(playerData)) return true;
        try (var files = Files.list(playerData)) {
            return files.noneMatch(path -> path.getFileName().toString().endsWith(".dat"));
        }
    }

    static List<String> lines() {
        if (settings == null) return DEFAULT_LINES;
        try {
            List<String> lines = List.of(settings.get("welcomeLines", String[].class));
            if (lines.size() <= 256 && lines.stream().mapToLong(String::length).sum() <= 32767) return lines;
            throw new IllegalArgumentException("Expected up to 256 lines and 32767 characters");
        } catch (RuntimeException error) {
            SkyBlock.getLogger().error("Invalid welcomeLines, showing default text", error);
            return DEFAULT_LINES;
        }
    }

    static WelcomeRewards read() {
        if (roster == null || settings == null) throw new IllegalStateException("First-player ledger unavailable");
        int limit = settings.get("firstPlayerLimit", Integer.class);
        var slots = List.of(settings.get("firstPlayerRewards", Slot[].class));
        var entries = List.of(roster.get("players", Entry[].class));
        return new WelcomeRewards(limit, slots, entries, players -> roster.setValue("players", players),
                roster.get("enrollmentOpen", Boolean.class));
    }
}
