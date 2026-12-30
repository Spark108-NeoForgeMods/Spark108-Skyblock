package ru.spark108.skyblock.gui.client.screen.info;

import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.data.Team;

import java.util.Locale;
import java.util.function.Consumer;

abstract class IslandMenu extends BaseScreen {
    protected enum Tab {
        TEAM(54), TERRITORY(72), SETTINGS(66), WORLD(41), ACCESS(55);

        final int width;

        Tab(int width) {
            this.width = width;
        }

        Component label() {
            return ComponentBuilder.text("protection." + this.name().toLowerCase(Locale.ROOT));
        }
    }

    protected Team team;

    protected IslandMenu(Team team) {
        super(Component.literal(team.getName()), 308, 232);
        this.team = team;
    }

    protected boolean canEdit() {
        var player = this.minecraft.player;
        return player != null && this.team.hasPlayer(player) && this.team.policy().isOwner(player.getUUID())
                && PermissionBridge.canManage(player, this.team, PermissionBridge.Node.SETTINGS);
    }

    protected void addTabs(Tab active, Consumer<Tab> select) {
        int left = 10;
        for (Tab tab : Tab.values()) {
            Button button = this.addRenderableWidget(Ui.tab(this.x(left), this.y(26), tab.width, 18,
                    tab.label(), tab == active, () -> select.accept(tab)));
            if (tab == Tab.ACCESS && !this.canEdit()) {
                button.active = false;
                button.setTooltip(Tooltip.create(ComponentBuilder.text("protection.owner_only")));
            }
            left += tab.width;
        }
    }
}
