package ru.spark108.skyblock.gui.client.screen.edit;

import com.mojang.authlib.GameProfile;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.base.list.PlayerListScreen;
import ru.spark108.skyblock.gui.client.screen.info.AllTeamsScreen;
import ru.spark108.skyblock.gui.client.screen.notification.YouSureScreen;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.data.Team;

import java.util.Set;
import java.util.UUID;

public class TeamPlayersScreen extends PlayerListScreen {

    private final Team team;
    private Button kickButton;

    public TeamPlayersScreen(Team team, BaseScreen prev) {
        super(ComponentBuilder.text("members").append(" · ").append(team.getName()), team.getPlayers(), prev);
        this.team = team;
    }

    @Override
    protected Component label(GameProfile player) {
        Component label = super.label(player);
        return this.selectable(player) ? label : label.copy().append(" · ").append(ComponentBuilder.text("protection.owner"));
    }

    @Override
    protected boolean selectable(GameProfile player) {
        return !this.team.policy().isOwner(player.getId());
    }

    @Override
    protected void addActions() {
        this.kickButton = this.action(0, 2, Action.DANGER, ComponentBuilder.text("kick"), () -> {
            Set<UUID> removalIds = this.selectedPlayers();
            this.minecraft.pushGuiLayer(new YouSureScreen(this, ComponentBuilder.text("you_sure_kick", removalIds.size()), () -> {
                SkyBlock.getNetwork().handleKickPlayers(this.team.getName(), removalIds);
                this.minecraft.setScreen(removalIds.contains(this.minecraft.player.getUUID())
                        ? new AllTeamsScreen() : new TeamPlayersScreen(this.team, this.previous));
            }));
        });
        this.addBack(2);
    }

    @Override
    protected void updateActions(int count) {
        this.kickButton.active = count > 0
                && PermissionBridge.canManage(this.minecraft.player, this.team, PermissionBridge.Node.MEMBERS);
    }
}
