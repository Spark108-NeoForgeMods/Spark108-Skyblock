package ru.spark108.skyblock.commands.team;

import ru.spark108.skyblock.protection.IslandAccess;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import ru.spark108.skyblock.commands.Suggestions;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.events.SkyblockManageTeamEvent;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;

public class RenameTeamCommand {

    static ArgumentBuilder<CommandSourceStack, ?> register() {
        return Commands.literal("rename")
                .then(Commands.argument("name", StringArgumentType.string())
                        .executes(context -> renameTeam(context.getSource(), StringArgumentType.getString(context, "name"), null))
                        .then(Commands.argument("team", StringArgumentType.string()).suggests(Suggestions.ALL_TEAMS)
                                .executes(context -> renameTeam(context.getSource(), StringArgumentType.getString(context, "name"), StringArgumentType.getString(context, "team")))));
    }

    private static int renameTeam(CommandSourceStack source, String newName, String oldName) throws CommandSyntaxException {
        WorldUtil.checkSkyblock(source);
        ServerLevel level = source.getLevel();
        SkyblockSavedData data = SkyblockSavedData.get(level);

        if (!RenameTeamCommand.tryRenaming(source, newName, oldName, data)) {
            return 0;
        }

        source.sendSuccess(() -> SkyComponents.SUCCESS_RENAME_TEAM.apply(newName), true);
        return 1;
    }

    private static boolean tryRenaming(CommandSourceStack source, String newName, @Nullable String oldName, SkyblockSavedData data) throws CommandSyntaxException {
        Team team;
        if (oldName == null) {
            ServerPlayer player = source.getPlayerOrException();
            team = data.getTeamFromPlayer(player);
            if (!IslandAccess.manage(player, team)) {
                source.sendFailure(SkyComponents.ERROR_USER_HAS_NO_TEAM);
                return false;
            }
        } else {
            team = data.getTeam(oldName);
            if (team == null) {
                source.sendFailure(SkyComponents.ERROR_TEAM_NOT_EXIST);
                return false;
            }
        }

        ServerPlayer player = oldName == null ? source.getPlayerOrException() : null;
        SkyblockManageTeamEvent.Rename event = SkyblockHooks.onRename(player, team, newName);
        RenameResult result = processRenameRequest(source, event, oldName == null);
        if (result != RenameResult.ALLOWED) {
            source.sendFailure(result.getMessage());
            return false;
        }

        String target = event.getNewName();
        if (target.isBlank() || target.length() > Team.MAX_NAME_LENGTH) {
            source.sendFailure(SkyComponents.ERROR_NAME_LENGTH.apply(target));
            return false;
        }
        Team existing = data.getTeam(target);
        if ("spawn".equalsIgnoreCase(target) || existing != null && existing != team) {
            source.sendFailure(SkyComponents.ERROR_TEAM_ALREADY_EXIST.apply(target));
            return false;
        }
        data.renameTeam(team, event.getPlayer(), target);
        return true;
    }

    private static RenameResult processRenameRequest(CommandSourceStack source, SkyblockManageTeamEvent.Rename event, boolean isPlayerRequest) {
        return switch (event.getResult()) {
            case DENY -> RenameResult.DENIED;
            case DEFAULT -> {
                if (!isPlayerRequest && !PermissionManager.INSTANCE.mayBypassLimitation(source)) {
                    yield RenameResult.NO_PERMISSION;
                }
                yield RenameResult.ALLOWED;
            }
            case ALLOW -> RenameResult.ALLOWED;
        };
    }

    private enum RenameResult {
        ALLOWED(null),
        DENIED(SkyComponents.DENIED_RENAME_TEAM),
        NO_PERMISSION(SkyComponents.DISABLED_RENAME_TEAM);

        private final Component message;

        RenameResult(Component message) {
            this.message = message;
        }

        public Component getMessage() {
            return this.message;
        }
    }
}
