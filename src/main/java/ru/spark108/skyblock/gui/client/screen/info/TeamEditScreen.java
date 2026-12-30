package ru.spark108.skyblock.gui.client.screen.info;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.config.common.SpawnConfig;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.edit.InvitablePlayersScreen;
import ru.spark108.skyblock.gui.client.screen.edit.JoinRequestsScreen;
import ru.spark108.skyblock.gui.client.screen.edit.TeamPlayersScreen;
import ru.spark108.skyblock.gui.client.screen.notification.YouSureScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.network.handler.SyncIslandLevel;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.permissions.PermissionBridge.Node;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.ToggleButtons;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.protection.IslandAccess;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

public class TeamEditScreen extends IslandMenu {
    private static final Component LEVEL = ComponentBuilder.text("directory.island_level");
    private static final Component MEMBERS = ComponentBuilder.text("members");
    private static final Component SPAWN = ComponentBuilder.text("island_spawn");

    @Nullable private final BaseScreen prev;
    private final Tooltip spawnHint = Tooltip.create(ComponentBuilder.text("update_spawn_here"));
    private final Tooltip denied = Tooltip.create(ComponentBuilder.text("missing_permissions"));
    private String coordinates;
    private Button updateSpawn;
    private Button teleportIsland;
    private Button teleportSpawn;
    private int waitingTicks;
    private int remoteLevelTicks;

    public TeamEditScreen(Team team, @Nullable BaseScreen prev) {
        super(team);
        this.prev = prev;
    }

    @Override
    protected void initContent() {
        var data = SkyblockSavedData.get(this.minecraft.player.level());
        Team latest = data.getTeam(this.team.getId());
        if (latest != null && latest != this.team) {
            this.team = latest;
            this.waitingTicks = 0;
        }
        var pos = this.team.getSpawnPoint().pos();
        this.coordinates = "X " + pos.getX() + "    Y " + pos.getY() + "    Z " + pos.getZ();
        this.addTabs(Tab.TEAM, tab -> this.minecraft.setScreen(new IslandScreen(this.team, this, tab)));
        this.addRenderableWidget(Ui.button(grid.x(2, 3), grid.y(0), grid.columnWidth(2, 3), grid.rowHeight(0),
                ComponentBuilder.text("top.title"), () -> this.minecraft.setScreen(new IslandTopScreen(this))));
        this.addRenderableWidget(new Button(grid.left(), grid.y(0), grid.x(2, 3) - grid.left() - 4, grid.rowHeight(0), LEVEL,
                b -> this.minecraft.setScreen(new IslandScoreScreen(this.team, this)), narration -> narration.get()) {
            @Override
            public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                long hundredths = SyncIslandLevel.current(team.getId());
                String level = IslandLevelText.format(hundredths, minecraft.getLanguageManager().getSelected());
                Ui.row(g, getX(), getY(), getWidth(), getHeight(), isHoveredOrFocused());
                Ui.center(g, LEVEL.getString() + " · " + level, getX() + 16, grid.textY(0), getWidth() - 32, Ui.theme().accent());
                Ui.right(g, ">", getX() + getWidth() - 16, grid.textY(0), 10, Ui.theme().accent());
            }
        }).setTooltip(Tooltip.create(ComponentBuilder.text("score.open")));
        this.addMembers();
        this.updateSpawn = this.addRenderableWidget(Ui.button(grid.left(), grid.y(6), grid.width(), grid.rowHeight(6),
                ComponentBuilder.button("update_spawn"), () -> {
                    this.updateSpawn.active = false;
                    this.waitingTicks = 60;
                    SkyBlock.getNetwork().updateIslandSpawn(this.team.getId());
                }));
        this.addNavigation();
        this.addTeamActions();
        this.remoteLevelTicks = 0;
        this.updateActions(data);
    }

    private void addMembers() {
        var player = this.minecraft.player;
        this.addRenderableWidget(Ui.button(grid.left(), grid.y(1), grid.columnWidth(0, 3), grid.rowHeight(1),
                MEMBERS.copy().append(" (" + this.team.getPlayers().size() + ")"), () -> this.minecraft.setScreen(new TeamPlayersScreen(this.team, this))));
        this.addRenderableWidget(Ui.button(grid.x(1, 3), grid.y(1), grid.columnWidth(1, 3), grid.rowHeight(1),
                ComponentBuilder.text("invite"), () -> this.minecraft.setScreen(new InvitablePlayersScreen(this.team, this))))
                .active = PermissionBridge.canManage(player, this.team, Node.INVITES);
        this.addRenderableWidget(Ui.button(grid.x(2, 3), grid.y(1), grid.columnWidth(2, 3), grid.rowHeight(1),
                ComponentBuilder.text("requests").append(" (" + this.team.getJoinRequests().size() + ")"),
                () -> this.minecraft.setScreen(new JoinRequestsScreen(this.team, this))))
                .active = PermissionBridge.canManage(player, this.team, Node.JOIN_REQUESTS);
        boolean settings = PermissionBridge.canManage(player, this.team, Node.SETTINGS);
        this.addRenderableWidget(Ui.toggle(grid.left(), grid.y(2), grid.width(), grid.rowHeight(2), ComponentBuilder.text("allow_visits"),
                () -> this.team.allowsVisits(), () -> ToggleButtons.toggleState(this.team, ToggleButtons.Type.VISITS))).active = settings;
        this.addRenderableWidget(Ui.toggle(grid.left(), grid.y(3), grid.width(), grid.rowHeight(3), ComponentBuilder.text("allow_requests"),
                () -> this.team.allowsJoinRequests(), () -> ToggleButtons.toggleState(this.team, ToggleButtons.Type.JOIN_REQUEST))).active = settings;
    }

    private void addNavigation() {
        boolean member = this.team.hasPlayer(this.minecraft.player);
        int columns = this.prev instanceof AllTeamsScreen ? 2 : 3;
        Component island = member ? ComponentBuilder.button("teleport_home") : ComponentBuilder.text("visit_team");
        this.teleportIsland = this.addRenderableWidget(Ui.primary(grid.left(), grid.y(7), grid.columnWidth(0, columns), grid.rowHeight(7),
                island, () -> SkyBlock.getNetwork().teleportToTeam(this.team, member ? SkyMeta.TeleportType.HOME : SkyMeta.TeleportType.VISIT)));
        this.teleportSpawn = this.addRenderableWidget(Ui.button(grid.x(1, columns), grid.y(7), grid.columnWidth(1, columns), grid.rowHeight(7),
                ComponentBuilder.button("teleport_spawn"), () -> SkyBlock.getNetwork().teleportToSpawn()));
        if (columns == 3) {
            this.addRenderableWidget(Ui.button(grid.x(2, columns), grid.y(7), grid.columnWidth(2, columns), grid.rowHeight(7),
                    ComponentBuilder.title("all_teams"), AllTeamsScreen::open));
        }
    }

    private void addTeamActions() {
        var player = this.minecraft.player;
        boolean member = this.team.hasPlayer(player);
        boolean delete = PermissionBridge.canManage(player, this.team, Node.DELETE);
        int columns = 1 + (member ? 1 : 0) + (delete ? 1 : 0);
        if (member) {
            Button leave = this.addRenderableWidget(Ui.button(grid.left(), grid.y(8), grid.columnWidth(0, columns), grid.rowHeight(8),
                    ComponentBuilder.button("leave_team"), () -> this.minecraft.pushGuiLayer(
                            new YouSureScreen(this, List.of(ComponentBuilder.text("you_sure_leave0"), ComponentBuilder.text("you_sure_leave1")),
                                    () -> SkyBlock.getNetwork().leaveTeam(player)))));
            leave.active = !this.team.policy().isOwner(player.getUUID())
                    && PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.TEAM_LEAVE);
            if (this.team.policy().isOwner(player.getUUID())) {
                leave.setTooltip(Tooltip.create(ComponentBuilder.text("protection.owner_leave")));
            }
        }
        if (delete) {
            int column = columns - 2;
            this.addRenderableWidget(Ui.danger(grid.x(column, columns), grid.y(8), grid.columnWidth(column, columns), grid.rowHeight(8),
                    ComponentBuilder.button("delete_team"), () -> this.minecraft.pushGuiLayer(
                            new YouSureScreen(this, List.of(
                                    ComponentBuilder.text("you_sure_delete0").append(" «" + this.team.getName() + "»?"),
                                    this.team.policy().purchasedRadius() > 0
                                            ? ComponentBuilder.text("you_sure_delete1").append("\n").append(ComponentBuilder.text(
                                                    "expansion.lost", this.team.policy().purchasedRadius()))
                                            : ComponentBuilder.text("you_sure_delete1")
                            ), () -> SkyBlock.getNetwork().deleteTeam(this.team)))));
        }
        this.addRenderableWidget(Ui.button(grid.x(columns - 1, columns), grid.y(8), grid.columnWidth(columns - 1, columns), grid.rowHeight(8),
                this.prev == null ? ComponentBuilder.text("close") : PREV_SCREEN_COMPONENT, this::onClose));
    }

    private void updateActions(SkyblockSavedData data) {
        var player = this.minecraft.player;
        var dimension = data.hasSeparateIslandWorlds() ? this.team.getTeamLevelKey() : SpawnConfig.spawnDimension;
        boolean allowed = PermissionBridge.canManage(player, this.team, Node.EDIT_SPAWNS);
        this.updateSpawn.active = allowed && player.level().dimension() == dimension && this.waitingTicks == 0;
        this.updateSpawn.setTooltip(allowed ? this.spawnHint : this.denied);

        boolean member = this.team.hasPlayer(player);
        // Normal level updates cover the player's own island and the island they are on.
        if (!member && !this.team.getId().equals(IslandAccess.islandId(player.level().dimension().location()))
                && PermissionBridge.has(player, Node.ADMIN) && --this.remoteLevelTicks <= 0) {
            SkyBlock.getNetwork().requestIslandLevel(this.team.getId());
            this.remoteLevelTicks = 20;
        }
        AllTeamsScreen.updateTeleport(player, this.teleportIsland, member ? SkyMeta.TeleportType.HOME : SkyMeta.TeleportType.VISIT);
        if (!member && !PermissionBridge.canVisit(player, this.team)) {
            this.teleportIsland.active = false;
            this.teleportIsland.setTooltip(Tooltip.create(SkyComponents.DISABLED_VISIT_TEAM));
        }
        AllTeamsScreen.updateTeleport(player, this.teleportSpawn, SkyMeta.TeleportType.SPAWN);
    }

    @Override
    public void tick() {
        if (this.minecraft.level == null || this.minecraft.player == null) return;
        var data = SkyblockSavedData.get(this.minecraft.level);
        Team current = data.getTeam(this.team.getId());
        if (current == null || !PermissionBridge.canView(this.minecraft.player, current)) {
            this.onClose();
        } else if (current != this.team) {
            this.rebuildWidgets();
        } else {
            if (this.waitingTicks > 0) this.waitingTicks--;
            this.updateActions(data);
        }
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.prev);
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);

        int height = grid.y(6) - grid.gap() - grid.y(4);
        int size = height - 6;
        Ui.row(g, grid.left(), grid.y(4), grid.width(), height, false);
        Ui.icon(g, "home", grid.left() + 4, grid.y(4) + 3, size);
        int left = grid.left() + size + 10;
        Ui.text(g, SPAWN.getString(), left, grid.textY(4), grid.right() - left - 6, Ui.theme().accent());
        Ui.text(g, this.coordinates, left, grid.textY(5), grid.right() - left - 6, Ui.theme().text());
    }
}
