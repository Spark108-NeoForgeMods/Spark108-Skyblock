package ru.spark108.skyblock.commands;

import ru.spark108.skyblock.protection.IslandAccess;
import net.minecraft.network.chat.Component;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import ru.spark108.skyblock.config.common.InventoryConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.util.CommandUtil;
import ru.spark108.skyblock.util.RandomUtility;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

public class LeaveCommand {

    public static ArgumentBuilder<CommandSourceStack, ?> register() {
        // Let the player leave a team
        return Commands.literal("leave")
                .executes(context -> leaveTeam(context.getSource()));
    }

    private static int leaveTeam(CommandSourceStack source) throws CommandSyntaxException {
        CommandUtil.ValidationResult validationResult = CommandUtil.validatePlayerTeam(source);
        if (validationResult == null) {
            return 0;
        }

        ServerPlayer player = validationResult.player();
        if (validationResult.team().policy().isOwner(player.getUUID())) {
            source.sendFailure(Component.literal("Сначала передайте владение участнику или удалите остров."));
            return 0;
        }
        switch (SkyblockHooks.onLeave(player, validationResult.team())) {
            case DENY:
                source.sendFailure(SkyComponents.DENIED_LEAVE_TEAM);
                return 0;
            case DEFAULT:
                if (!PermissionManager.INSTANCE.hasPermission(player, PermissionManager.Permission.TEAM_LEAVE)) {
                    source.sendFailure(SkyComponents.DISABLED_MANAGE_TEAMS);
                    return 0;
                }
                break;
            case ALLOW:
                break;
        }

        if (InventoryConfig.dropItems) {
            RandomUtility.dropInventories(player);
        }

        SkyblockSavedData data = validationResult.data();
        data.removePlayerFromTeam(player);
        source.sendSuccess(() -> SkyComponents.SUCCESS_LEFT_TEAM, true);
        RandomUtility.deleteTeamIfEmpty(data, validationResult.team());
        WorldUtil.teleportToIsland(player, data.getSpawn());
        return 1;
    }
}
