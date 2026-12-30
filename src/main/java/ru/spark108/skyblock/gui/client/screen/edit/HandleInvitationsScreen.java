package ru.spark108.skyblock.gui.client.screen.edit;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.base.list.TeamListScreen;
import ru.spark108.skyblock.gui.client.screen.info.AllTeamsScreen;
import ru.spark108.skyblock.gui.client.screen.notification.YouSureScreen;
import ru.spark108.skyblock.gui.network.handler.AnswerInvitation;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;

import java.util.List;
import java.util.Objects;

public class HandleInvitationsScreen extends TeamListScreen {

    public static final Component TITLE = ComponentBuilder.title("invitations");

    public HandleInvitationsScreen() {
        super(TITLE, HandleInvitationsScreen.collectInvited());
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new HandleInvitationsScreen());
    }

    @Override
    protected void answer(Team team, boolean accept) {
        Component question = ComponentBuilder.text(accept ? "you_sure_join" : "you_sure_ignore", team.getName());
        this.minecraft.pushGuiLayer(new YouSureScreen(this, question, () -> {
            SkyBlock.getNetwork().handleInvitationAnswer(team.getName(), accept ? AnswerInvitation.Type.ACCEPT : AnswerInvitation.Type.IGNORE);
            this.minecraft.setScreen(accept ? null : new HandleInvitationsScreen());
        }));
    }

    @Override
    protected void addActions() {
        this.action(0, 1, Action.NORMAL, PREV_SCREEN_COMPONENT, AllTeamsScreen::open);
    }

    private static List<Team> collectInvited() {
        Minecraft minecraft = Minecraft.getInstance();
        SkyblockSavedData data = SkyblockSavedData.get(minecraft.level);
        return data.getInvites(minecraft.player).stream().map(data::getTeam).filter(Objects::nonNull).toList();
    }
}
