package ru.spark108.skyblock.util;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;

public class CommandUtil {

    @Nullable
    public static ValidationResult validatePlayerTeam(CommandSourceStack source) throws CommandSyntaxException {
        WorldUtil.checkSkyblock(source);
        ServerLevel level = source.getLevel();
        SkyblockSavedData data = SkyblockSavedData.get(level);
        ServerPlayer player = source.getPlayerOrException();

        Team team = data.getTeamFromPlayer(player);
        if (team == null) {
            source.sendFailure(SkyComponents.ERROR_USER_HAS_NO_TEAM);
            return null;
        }

        return new ValidationResult(player, data, team);
    }

    @Nullable
    public static ValidationResult validateTeamExistence(CommandSourceStack source, String name) throws CommandSyntaxException {
        WorldUtil.checkSkyblock(source);
        ServerLevel level = source.getLevel();
        SkyblockSavedData data = SkyblockSavedData.get(level);

        ServerPlayer player = source.getPlayerOrException();
        Team team = data.getTeam(name);

        if (team == null) {
            source.sendFailure(SkyComponents.ERROR_TEAM_NOT_EXIST);
            return null;
        }

        return new ValidationResult(player, data, team);
    }

    public record ValidationResult(ServerPlayer player, SkyblockSavedData data, Team team) {}
}
