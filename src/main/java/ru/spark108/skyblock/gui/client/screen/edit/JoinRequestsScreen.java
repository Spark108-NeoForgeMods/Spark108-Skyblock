package ru.spark108.skyblock.gui.client.screen.edit;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.base.list.PlayerListScreen;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.gui.components.Button;
import ru.spark108.skyblock.data.Team;

public class JoinRequestsScreen extends PlayerListScreen {

    private final Team team;
    private Button acceptButton;
    private Button denyButton;

    public JoinRequestsScreen(Team team, BaseScreen prev) {
        super(ComponentBuilder.text("requests"), team.getJoinRequests(), prev);
        this.team = team;
    }

    @Override
    protected void addActions() {
        this.acceptButton = this.action(0, 3, Action.PRIMARY, ComponentBuilder.button("accept"), () -> this.submit(true));
        this.denyButton = this.action(1, 3, Action.DANGER, ComponentBuilder.button("deny"), () -> this.submit(false));
        this.addBack(3);
    }

    private void submit(boolean accept) {
        SkyBlock.getNetwork().handleJoinRequests(this.team.getId(), this.selectedPlayers(), accept);
        this.minecraft.setScreen(this.previous);
    }

    @Override
    protected void updateActions(int count) {
        this.acceptButton.active = count > 0;
        this.denyButton.active = count > 0;
    }
}
