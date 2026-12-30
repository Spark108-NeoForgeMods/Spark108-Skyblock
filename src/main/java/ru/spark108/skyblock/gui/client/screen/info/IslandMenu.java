package ru.spark108.skyblock.gui.client.screen.info;

import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.MenuLayout;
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
        TEAM(54, "home"), TERRITORY(72, "achievements"), SETTINGS(66, "settings"), WORLD(41, "spawn"), ACCESS(55, "quests");

        final int width;

        final String icon;

        Tab(int width, String icon) {
            this.icon = icon;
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

    protected boolean canEdit(PermissionBridge.Node action) {
        var player = this.minecraft.player;
        return player != null && PermissionBridge.canManage(player, this.team, action);
    }

    protected boolean hasAccessTab() {
        return canEdit(PermissionBridge.Node.ACCESS) || canEdit(PermissionBridge.Node.TRANSFER);
    }

    /** Nine rows, from the section selector to the navigation bar. Coordinates are absolute. */
    record Grid(int left, int top, int width, int height) {
        int gap() {
            return height >= 210 ? 4 : height >= 185 ? 3 : 2;
        }

        int y(int row) {
            return top + (height + gap()) * row / 9;
        }

        int rowHeight(int row) {
            return y(row + 1) - y(row) - gap();
        }

        int textY(int row) {
            return y(row) + (rowHeight(row) - 9) / 2;
        }

        int x(int column, int count) {
            return left + (width + 4) * column / count;
        }

        int columnWidth(int column, int count) {
            return x(column + 1, count) - x(column, count) - 4;
        }

        int right() {
            return left + width;
        }
    }

    protected Grid grid;

    @Override
    protected boolean wideLayout() { return true; }

    protected void addTabs(Tab active, Consumer<Tab> select) {
        MenuLayout layout = new MenuLayout(this.xSize, this.ySize);
        this.grid = new Grid(this.x(layout.left()), this.y(layout.top()), layout.contentWidth(), layout.bottom() - layout.top());
        int start = 0;
        int count = Tab.values().length;
        int height = layout.bottom() - layout.top() + 4;
        for (Tab tab : Tab.values()) {
            Button button;
            if (layout.sidebar()) {
                int top = layout.top() + height * tab.ordinal() / count;
                int bottom = layout.top() + height * (tab.ordinal() + 1) / count - 4;
                button = Ui.navigation(this.x(10), this.y(top), layout.sidebarWidth(), bottom - top,
                        tab.label(), tab.icon, tab == active, () -> select.accept(tab));
            } else {
                int left = start * layout.contentWidth() / 288;
                start += tab.width;
                button = Ui.tab(this.x(10 + left), this.y(30), start * layout.contentWidth() / 288 - left, 18,
                        tab.label(), tab == active, () -> select.accept(tab));
            }
            if (tab == Tab.ACCESS && !this.hasAccessTab()) {
                button.active = false;
                button.setTooltip(Tooltip.create(ComponentBuilder.text("protection.owner_only")));
            }
            this.addRenderableWidget(button);
        }
    }
}
