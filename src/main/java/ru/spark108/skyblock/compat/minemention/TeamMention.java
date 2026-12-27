package ru.spark108.skyblock.compat.minemention;

import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.util.SkyComponents;
import io.github.noeppi_noeppi.mods.minemention.api.SpecialMention;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Predicate;

public class TeamMention implements SpecialMention {

    public static final TeamMention INSTANCE = new TeamMention();

    @Override
    public MutableComponent description() {
        return SkyComponents.MINEMENTION_TEAM;
    }

    @Override
    public Predicate<ServerPlayer> selectPlayers(ServerPlayer sender) {
        SkyblockSavedData data = SkyblockSavedData.get(sender.level());
        Team team = data.getTeamFromPlayer(sender);

        if (team == null) return player -> false;

        return team::hasPlayer;
    }

    @Override
    public boolean available(ServerPlayer sender) {
        return SkyblockSavedData.get(sender.level()).hasPlayerTeam(sender);
    }
}
