package ru.spark108.skyblock.commands.invitation;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import ru.spark108.skyblock.commands.Suggestions;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.events.SkyblockJoinRequestEvent;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.util.CommandUtil;
import ru.spark108.skyblock.util.SkyComponents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

public class JoinCommand {

    public static ArgumentBuilder<CommandSourceStack, ?> register() {
        // Invites the given player
        return Commands.literal("join")
                .then(Commands.argument("team", StringArgumentType.string()).suggests(Suggestions.ALL_TEAMS)
                        .executes(context -> sendJoinRequest(context.getSource(), StringArgumentType.getString(context, "team"))));
    }

    private static int sendJoinRequest(CommandSourceStack source, String teamName) throws CommandSyntaxException {
        CommandUtil.ValidationResult validationResult = CommandUtil.validateTeamExistence(source, teamName);
        if (validationResult == null) {
            return 0;
        }

        ServerPlayer player = validationResult.player();
        Team team = validationResult.team();

        if (team.policy().banned().contains(player.getUUID())) {
            source.sendFailure(net.minecraft.network.chat.Component.literal("Вступление на этот остров запрещено"));
            return 0;
        }
        if (validationResult.data().hasPlayerTeam(player)) {
            source.sendFailure(SkyComponents.ERROR_USER_HAS_TEAM);
            return 0;
        }

        SkyblockJoinRequestEvent.SendRequest event = SkyblockHooks.onSendJoinRequest(player, team);
        switch (event.getResult()) {
            case DENY:
                source.sendFailure(SkyComponents.DENIED_JOIN_REQUEST);
                return 0;
            case DEFAULT:
                if (!PermissionManager.INSTANCE.mayExecuteOpCommand(player)) {
                    if (!PermissionManager.INSTANCE.hasPermission(player, PermissionManager.Permission.TEAM_HANDLE_INVITES)) {
                        source.sendFailure(SkyComponents.DISABLED_JOIN_REQUEST);
                        return 0;
                    }

                    if (!team.allowsJoinRequests()) {
                        source.sendFailure(SkyComponents.DISABLED_TEAM_JOIN_REQUEST);
                        return 0;
                    }
                }
                break;
            case ALLOW:
                break;
        }

        team.sendJoinRequest(player);
        source.sendSuccess(() -> SkyComponents.SUCCESS_JOIN_REQUEST.apply(teamName), true);
        return 1;
    }
}
