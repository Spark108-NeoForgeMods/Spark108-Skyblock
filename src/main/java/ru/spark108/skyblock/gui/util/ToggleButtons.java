package ru.spark108.skyblock.gui.util;

import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.SkyBlock;

public class ToggleButtons {

    public static void toggleState(Team team, Type type) {
        switch (type) {
            case VISITS -> team.setAllowVisit(!team.allowsVisits());
            case JOIN_REQUEST -> team.setAllowJoinRequest(!team.allowsJoinRequests());
        }
        SkyBlock.getNetwork().toggleState(team, type);
    }

    public enum Type {
        VISITS,
        JOIN_REQUEST
    }
}
