package ru.spark108.skyblock.compat.heracles;

import ru.spark108.skyblock.client.GameProfileCache;
import ru.spark108.skyblock.config.common.HeraclesConfig;
import ru.spark108.skyblock.util.SkyComponents;
import earth.terrarium.heracles.api.client.settings.Settings;
import earth.terrarium.heracles.api.tasks.QuestTaskDisplayFormatter;
import earth.terrarium.heracles.api.tasks.client.QuestTaskWidgets;
import earth.terrarium.heracles.api.tasks.client.display.TaskTitleFormatter;
import earth.terrarium.heracles.api.tasks.client.display.TaskTitleFormatters;
import earth.terrarium.heracles.common.handlers.progress.QuestProgressHandler;
import earth.terrarium.heracles.common.handlers.progress.QuestsProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Collection;
import java.util.UUID;

public class HeraclesCompat {

    public static final String MODID = "heracles";

    public static void registerHeracles() {
        SpreadLocationTask.register();
        QuestTaskDisplayFormatter.register(SpreadLocationTask.TYPE, ((progress, task) -> String.format("%d/%d", task.storage().read(progress.progress()) ? 1 : 0, 1)));
        TaskTitleFormatter.register(SpreadLocationTask.TYPE, task -> {
            if (task.predicate().getSpreads().size() > 1) {
                return Component.translatable(TaskTitleFormatters.toTranslationKey(task, false), task.predicate().getSpreads().size());
            } else {
                return Component.translatable(TaskTitleFormatters.toTranslationKey(task, true));
            }
        });
        NeoForge.EVENT_BUS.register(new HeraclesEventHandler());
    }

    public static void resetQuestProgress(Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            HeraclesCompat.resetQuestProgress(player);
        }
    }

    public static void resetQuestProgress(ServerPlayer player) {
        if (!HeraclesConfig.resetQuestProgress || player.hasPermissions(2)) {
            return;
        }

        QuestProgressHandler.getProgress(player.server, player.getUUID()).reset(player);
        player.sendSystemMessage(SkyComponents.HERACLES_RESET_QUEST_PROGRESS, true);
    }

    public static void resetQuestProgress(MinecraftServer server, UUID player) {
        if (!HeraclesConfig.resetQuestProgress || server.getProfilePermissions(GameProfileCache.get(player)) >= 2) {
            return;
        }

        QuestsProgress questsProgress = QuestProgressHandler.getProgress(server, player);
        ServerPlayer onlinePlayer = server.getPlayerList().getPlayer(player);
        if (onlinePlayer != null) {
            questsProgress.reset(onlinePlayer);
        } else {
            questsProgress.progress().forEach((id, progress) -> {
                progress.reset();
            });
        }
    }

    public static void registerHeraclesClient() {
        Settings.register(SpreadLocationTask.TYPE, SpreadTaskSettings.INSTANCE);
        QuestTaskWidgets.registerSimple(SpreadLocationTask.TYPE, SpreadTaskWidget::new);
    }
}
