package ru.spark108.skyblock.gui.client.screen.info;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.CreateTeamScreen;
import ru.spark108.skyblock.gui.client.screen.edit.HandleInvitationsScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.client.widget.ScrollbarWidget;
import ru.spark108.skyblock.gui.config.ClientConfig;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.tooltip.SmallTextTooltip;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.TextHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import ru.spark108.skyblock.config.common.PermissionsConfig;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.util.RandomUtility;
import ru.spark108.skyblock.util.SkyComponents;

import javax.annotation.Nonnull;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class AllTeamsScreen extends BaseScreen {

    public static final int ENTRIES = 8;
    private static final int TOP = 61;
    private static final int ROW_HEIGHT = 15;
    private static final int CONTENT_WIDTH = 288;
    private static final int HALF_WIDTH = 142;
    private static final Component NAME = ComponentBuilder.text("name");
    private static final Component MEMBERS = ComponentBuilder.text("members");
    private static final Component EMPTY = ComponentBuilder.text("directory.empty");
    private static final Component SORT_BY = ComponentBuilder.button("filter.sort_by");
    private static final Component CLICK_ME = ComponentBuilder.text("click_me").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY);

    private SkyblockSavedData data;
    private List<Team> teams = List.of();
    private Team playerTeam;
    private Team hoveredTeam;
    private ScrollbarWidget scrollbar;
    private Button yourTeamButton;
    private Button teleportHome;
    private Button teleportSpawn;

    private boolean filtersOpen;
    private boolean visitsOnly;
    private boolean requestsOnly;
    private boolean hideEmpty = true;
    private boolean invertSort;
    private SortOrder sortOrder = SortOrder.ALPHABETICAL;

    public AllTeamsScreen() {
        super(ComponentBuilder.title("all_teams"), 308, 232);
    }

    public static void open() {
        SkyBlock.getNetwork().updateSkyblockSavedData();
        Minecraft.getInstance().setScreen(new AllTeamsScreen());
    }

    @Override
    protected void initContent() {
        Player player = this.minecraft.player;
        this.data = SkyblockSavedData.get(this.minecraft.level);
        this.playerTeam = this.data.getTeamFromPlayer(player);
        List<Team> islands = this.data.getTeams().stream()
                .filter(team -> !team.isSpawn() && !team.getName().isEmpty())
                .toList();
        this.teams = islands.stream()
                .filter(team -> !this.visitsOnly || PermissionBridge.canVisit(player, team))
                .filter(team -> !this.requestsOnly || (team.allowsJoinRequests() && !team.policy().banned().contains(player.getUUID())))
                .filter(team -> !this.hideEmpty || !team.isEmpty())
                .sorted(this.sortOrder.comparator(this.invertSort))
                .toList();

        this.addRenderableWidget(Ui.tab(this.x(10), this.y(26), HALF_WIDTH, 18,
                ComponentBuilder.text("directory.list").append(" (" + this.teams.size() + "/" + islands.size() + ")"),
                !this.filtersOpen, () -> this.showFilters(false)));
        this.addRenderableWidget(Ui.tab(this.x(156), this.y(26), HALF_WIDTH, 18,
                ComponentBuilder.text("filter").append(" (" + this.countEnabledFilters() + ")"),
                this.filtersOpen, () -> this.showFilters(true)));

        int offset = this.scrollbar == null ? 0 : this.scrollbar.getOffset();
        this.scrollbar = new ScrollbarWidget(this, 286, TOP, 12, ENTRIES * ROW_HEIGHT - 1);
        this.updateScrollbar();
        this.scrollbar.setOffset(Math.min(offset, Math.max(0, this.teams.size() - ENTRIES)));
        if (this.filtersOpen) {
            this.addFilters();
        } else {
            for (int i = 0; i < Math.min(ENTRIES, this.teams.size()); i++) this.addTeamRow(i);
        }
        this.addActions(player);
    }

    private void showFilters(boolean open) {
        this.filtersOpen = open;
        this.rebuildWidgets();
    }

    private void applyFilters() {
        this.scrollbar.setOffset(0);
        this.rebuildWidgets();
    }

    private void addFilters() {
        this.addToggle(47, ComponentBuilder.text("filter.visits"), this.visitsOnly, () -> this.visitsOnly = !this.visitsOnly);
        this.addToggle(66, ComponentBuilder.text("filter.join_requests"), this.requestsOnly, () -> this.requestsOnly = !this.requestsOnly);
        this.addToggle(85, ComponentBuilder.text("filter.empty_teams"), this.hideEmpty, () -> this.hideEmpty = !this.hideEmpty);
        for (SortOrder order : SortOrder.values()) {
            int index = order.ordinal();
            this.addRenderableWidget(Ui.segment(this.x(10 + 146 * (index % 2)), this.y(120 + 20 * (index / 2)), HALF_WIDTH, 18,
                    order.getName(), this.sortOrder == order, () -> {
                        this.sortOrder = order;
                        this.applyFilters();
                    }));
        }
        this.addToggle(162, ComponentBuilder.button("filter.invert"), this.invertSort, () -> this.invertSort = !this.invertSort);
    }

    private void addToggle(int y, Component label, boolean value, Runnable change) {
        this.addRenderableWidget(Ui.toggle(this.x(10), this.y(y), CONTENT_WIDTH, 18, label, value, () -> {
            change.run();
            this.applyFilters();
        }));
    }

    private void addActions(Player player) {
        if (this.playerTeam == null) {
            this.yourTeamButton = null;
            this.teleportHome = null;
            int invites = this.data.getInvites(player).size();
            Button create = this.addRenderableWidget(Ui.button(this.x(10), this.y(184), invites > 0 ? 154 : CONTENT_WIDTH, 18,
                    ComponentBuilder.title("create_team"), CreateTeamScreen::open));
            create.setTooltip(Tooltip.create(OPEN_NEW_SCREEN));
            create.active = PermissionBridge.has(player, PermissionBridge.Node.CREATE);
            if (invites > 0) {
                this.addRenderableWidget(Ui.button(this.x(168), this.y(184), 130, 18,
                        ComponentBuilder.button("review_invites").append(" (" + invites + ")"), HandleInvitationsScreen::open))
                        .setTooltip(Tooltip.create(OPEN_NEW_SCREEN));
            }
        } else {
            Component label = ComponentBuilder.text("your_team").append(" ").append(this.playerTeam.getName());
            this.yourTeamButton = this.addRenderableWidget(Ui.button(this.x(10), this.y(184), CONTENT_WIDTH, 18,
                    label, () -> this.minecraft.setScreen(new TeamEditScreen(this.playerTeam, this))));
            this.teleportHome = this.addRenderableWidget(Ui.button(this.x(10), this.y(206), HALF_WIDTH, 18,
                    ComponentBuilder.button("teleport_home"), () -> SkyBlock.getNetwork().teleportToTeam(this.playerTeam, SkyMeta.TeleportType.HOME)));
        }
        boolean solo = this.playerTeam == null;
        this.teleportSpawn = this.addRenderableWidget(Ui.button(this.x(solo ? 10 : 156), this.y(206), solo ? CONTENT_WIDTH : HALF_WIDTH, 18,
                ComponentBuilder.button(solo ? "teleport_spawn_long" : "teleport_spawn"), () -> SkyBlock.getNetwork().teleportToSpawn()));
        this.updateTeleports(player);
    }

    private int rowWidth() {
        return this.scrollbar.isEnabled() ? CONTENT_WIDTH - 16 : CONTENT_WIDTH;
    }

    private Team teamAt(int slot) {
        return this.teams.get(this.scrollbar.getOffset() + slot);
    }

    private void addTeamRow(int slot) {
        Button row = new Button(this.x(10), this.y(TOP + slot * ROW_HEIGHT), this.rowWidth(), ROW_HEIGHT - 1,
                Component.literal(this.teamAt(slot).getName()), ignored -> this.openTeam(this.teamAt(slot)), narration -> narration.get()) {
            @Override
            public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                Team team = teamAt(slot);
                Ui.row(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.isHoveredOrFocused());
                int y = this.getY() + 3;
                String name = TextHelper.shorten(font, team.getName(), this.getWidth() - 84);
                int color = team.isEmpty() ? Ui.theme().danger() : team == playerTeam ? Ui.theme().accent() : Ui.theme().text();
                g.drawString(font, name, this.getX() + 5, y, color, false);
                String members = Integer.toString(team.getPlayers().size());
                g.drawString(font, members, this.getX() + this.getWidth() - 5 - font.width(members), y, Ui.theme().muted(), false);
                if (this.isHovered()) hoveredTeam = team;
            }
        };
        this.scrollbar.addListener((before, after) -> row.setMessage(Component.literal(this.teamAt(slot).getName())));
        this.addRenderableWidget(row);
    }

    private void openTeam(Team team) {
        if (team.hasPlayer(this.minecraft.player) || PermissionBridge.INSTANCE.mayBypassLimitation(this.minecraft.player)) {
            this.minecraft.setScreen(new TeamEditScreen(team, this));
        } else {
            this.minecraft.setScreen(new TeamInfoScreen(team, this));
        }
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);
        this.hoveredTeam = null;
        if (this.filtersOpen) {
            g.drawString(this.font, SORT_BY, this.x(15), this.y(108), Ui.theme().muted(), false);
        } else if (this.teams.isEmpty()) {
            g.drawString(this.font, EMPTY, this.centeredX(this.font.width(EMPTY)), this.y(109), Ui.theme().muted(), false);
        } else {
            g.drawString(this.font, NAME, this.x(15), this.y(49), Ui.theme().muted(), false);
            g.drawString(this.font, MEMBERS, this.x(5 + this.rowWidth() - this.font.width(MEMBERS)), this.y(49), Ui.theme().muted(), false);
            if (this.scrollbar.isEnabled()) this.scrollbar.render(g, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public void renderForeground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (this.yourTeamButton != null && this.yourTeamButton.isHovered()) this.hoveredTeam = this.playerTeam;
        if (this.hoveredTeam != null) this.renderTeamTooltip(g, mouseX, mouseY, this.hoveredTeam);
    }

    private void renderTeamTooltip(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, @Nonnull Team team) {
        List<Component> textLines = List.of(Component.literal(team.getName()), CLICK_ME);
        List<Component> smallTextLines = new ArrayList<>();
        if (this.minecraft.options.advancedItemTooltips) {
            smallTextLines.add(ComponentBuilder.text("team_id").append(": " + team.getId().toString()));
        }
        smallTextLines.add(ComponentBuilder.text("members").append(": " + team.getPlayers().size()));
        smallTextLines.add(ComponentBuilder.text("created_at").append(": " + ClientConfig.date.format(new Date(team.getCreatedAt()))));
        smallTextLines.add(ComponentBuilder.text("last_changed").append(": " + ClientConfig.date.format(new Date(team.getLastChanged()))));
        guiGraphics.renderTooltip(this.minecraft.font, textLines, Optional.of(new SmallTextTooltip(smallTextLines, Color.GRAY)), mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return this.scrollbar.pageKey(keyCode, ENTRIES) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return this.scrollbar.isEnabled() && this.scrollbar.mouseClicked(mouseX, mouseY, button)
                || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (this.scrollbar.isEnabled()) this.scrollbar.mouseMoved(mouseX, mouseY);
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return this.scrollbar.mouseReleased(mouseX, mouseY, button) || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return this.scrollbar.mouseScrolled(mouseX, mouseY, scrollX, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    public void updateScrollbar() {
        this.scrollbar.setEnabled(!this.filtersOpen && this.teams.size() > ENTRIES);
        this.scrollbar.setMaxOffset(Math.max(0, this.teams.size() - ENTRIES));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.minecraft.level == null || this.minecraft.player == null) return;
        SkyblockSavedData snapshot = SkyblockSavedData.get(this.minecraft.level);
        if (snapshot != this.data && snapshot.getSpawnOption().isPresent()) {
            this.rebuildWidgets();
        } else {
            this.updateTeleports(this.minecraft.player);
        }
    }

    private void updateTeleports(Player player) {
        if (this.teleportHome != null) {
            this.updateTeleport(player, this.teleportHome, PermissionManager.Permission.TELEPORT_HOME,
                    SkyMeta.TeleportType.HOME, PermissionsConfig.Teleports.Cooldowns.homeCooldown);
        }
        this.updateTeleport(player, this.teleportSpawn, PermissionManager.Permission.TELEPORT_TO_SPAWN,
                SkyMeta.TeleportType.SPAWN, PermissionsConfig.Teleports.Cooldowns.spawnCooldown);
    }

    private void updateTeleport(Player player, Button button, PermissionManager.Permission permission, SkyMeta.TeleportType type, int cooldown) {
        boolean allowed = PermissionBridge.INSTANCE.hasPermission(player, permission);
        button.active = allowed;
        if (!allowed || PermissionBridge.INSTANCE.mayBypassLimitation(player)) {
            button.setTooltip(null);
            return;
        }
        SkyMeta meta = this.data.getOrCreateMetaInfo(player);
        long now = player.level().getGameTime();
        button.active = meta.canTeleport(type, now);
        button.setTooltip(button.active ? null : Tooltip.create(SkyComponents.ERROR_COOLDOWN.apply(
                RandomUtility.formattedCooldown(cooldown - (now - meta.getLastTeleport(type))))));
    }

    public int countEnabledFilters() {
        return (this.visitsOnly ? 1 : 0) + (this.requestsOnly ? 1 : 0) + (this.hideEmpty ? 1 : 0);
    }

    public enum SortOrder {
        ALPHABETICAL(ComponentBuilder.button("filter.alphabetical"), Comparator.comparing(team -> team.getName().toLowerCase(Locale.ROOT))),
        CREATION_DATE(ComponentBuilder.button("filter.creation_date"), Comparator.comparing(Team::getCreatedAt)),
        LAST_MODIFIED(ComponentBuilder.button("filter.last_modified"), Comparator.comparing(Team::getLastChanged)),
        MEMBER_COUNT(ComponentBuilder.button("filter.member_count"), Comparator.comparing(team -> team.getPlayers().size()));

        private final Component name;
        private final Comparator<Team> comparator;

        SortOrder(Component name, Comparator<Team> comparator) {
            this.name = name;
            this.comparator = comparator;
        }

        public Component getName() {
            return this.name;
        }

        public Comparator<Team> comparator() {
            return this.comparator(false);
        }

        public Comparator<Team> comparator(boolean invert) {
            return invert ? this.comparator.reversed() : this.comparator;
        }
    }
}
