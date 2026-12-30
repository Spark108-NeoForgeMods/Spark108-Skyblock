package ru.spark108.skyblock.gui.client.screen.info;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.CreateTeamScreen;
import ru.spark108.skyblock.gui.client.screen.MenuLayout;
import ru.spark108.skyblock.gui.client.screen.edit.HandleInvitationsScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.client.ui.UiEditBox;
import ru.spark108.skyblock.gui.client.widget.ScrollbarWidget;
import ru.spark108.skyblock.gui.config.ClientConfig;
import ru.spark108.skyblock.gui.network.handler.SyncIslandLevel;
import ru.spark108.skyblock.gui.network.handler.SyncTeleportTimes;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.tooltip.SmallTextTooltip;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;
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

    private static final int TOP = 34;
    private static final int SEARCH_TOP = TOP + 22;
    private static final int ROWS_TOP = SEARCH_TOP + 22;
    private static final Component SEARCH = ComponentBuilder.text("directory.search");
    private static final Component MEMBERS = ComponentBuilder.text("members");
    private static final Component ISLAND_LEVEL = ComponentBuilder.text("directory.island_level");
    private static final Component EMPTY = ComponentBuilder.text("directory.empty");
    private static final Component SORT_BY = ComponentBuilder.button("filter.sort_by");
    private static final Component CLICK_ME = ComponentBuilder.text("click_me").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY);

    private SkyblockSavedData data;
    private int total;
    private List<Team> filtered = List.of();
    private List<Team> teams = List.of();
    private final List<Button> rows = new ArrayList<>();
    private Button listTab;
    private UiEditBox searchBox;
    private MenuLayout layout;
    private String query = "";
    private Team playerTeam;
    private Team hoveredTeam;
    private boolean hoveredLevel;
    private ScrollbarWidget scrollbar;
    private Button yourTeamButton;
    private Button teleportHome;
    private Button teleportSpawn;
    private int actionTop;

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
    protected boolean wideLayout() {
        return true;
    }

    private boolean split() {
        return this.layout.sidebar();
    }

    private int actionWidth() {
        return this.split() ? this.xSize / 3 - 6 : this.xSize - 20;
    }

    private int listLeft() {
        return this.split() ? 20 + this.actionWidth() : 10;
    }

    private int listWidth() {
        return this.xSize - this.listLeft() - 10;
    }

    private int listBottom() {
        return this.ySize - (this.split() ? 10 : 54);
    }

    private int pageSize() {
        return (this.listBottom() - ROWS_TOP + 2) / 17;
    }

    private int actionHeight() {
        return this.split() ? this.ySize / 10 : 18;
    }

    @Override
    protected void initContent() {
        this.layout = new MenuLayout(this.xSize, this.ySize);
        Player player = this.minecraft.player;
        this.data = SkyblockSavedData.get(this.minecraft.level);
        this.playerTeam = this.data.getTeamFromPlayer(player);
        List<Team> islands = this.data.getTeams().stream()
                .filter(team -> !team.isSpawn() && !team.getName().isEmpty())
                .toList();
        this.total = islands.size();
        this.filtered = islands.stream()
                .filter(team -> !this.visitsOnly || PermissionBridge.canVisit(player, team))
                .filter(team -> !this.requestsOnly || (team.allowsJoinRequests() && !team.policy().banned().contains(player.getUUID())))
                .filter(team -> !this.hideEmpty || !team.isEmpty())
                .sorted(this.sortOrder.comparator(this.invertSort))
                .toList();

        int left = this.listLeft();
        int topWidth = Math.min(84, this.listWidth() / 4);
        int half = (this.listWidth() - topWidth - 8) / 2;
        this.listTab = this.addRenderableWidget(Ui.tab(this.x(left), this.y(TOP), half, 18, Component.empty(),
                !this.filtersOpen, () -> this.showFilters(false)));
        this.addRenderableWidget(Ui.tab(this.x(left + half + 4), this.y(TOP), this.listWidth() - half - topWidth - 8, 18,
                ComponentBuilder.text("filter").append(" (" + this.countEnabledFilters() + ")"),
                this.filtersOpen, () -> this.showFilters(true)));
        this.addRenderableWidget(Ui.tab(this.x(left + this.listWidth() - topWidth), this.y(TOP), topWidth, 18,
                ComponentBuilder.text("top.tab"), false, () -> this.minecraft.setScreen(new IslandTopScreen(this))))
                .setTooltip(Tooltip.create(ComponentBuilder.text("top.title")));

        int offset = this.scrollbar == null ? 0 : this.scrollbar.getOffset();
        this.rows.clear();
        this.scrollbar = new ScrollbarWidget(this, this.xSize - 22, ROWS_TOP, 12, this.listBottom() - ROWS_TOP - 2);
        this.scrollbar.addListener((before, after) -> this.updateRows());
        if (this.filtersOpen) {
            this.addFilters();
        } else {
            this.addSearch();
            for (int i = 0; i < this.pageSize(); i++) this.addTeamRow(i);
        }
        this.applySearch(this.query, offset);
        this.addActions(player);
    }

    private void addSearch() {
        int width = this.listWidth() - 110;
        var search = new UiEditBox(this.font, this.x(this.listLeft()), this.y(SEARCH_TOP), width, 18, SEARCH);
        this.searchBox = search;
        search.setMaxLength(Team.MAX_NAME_LENGTH);
        search.setHint(SEARCH);
        search.setTooltip(Tooltip.create(SEARCH.copy().append(" (Ctrl+F)")));
        search.setValue(this.query);
        this.addRenderableWidget(search);
        Component label = ComponentBuilder.text("directory.clear");
        Button clear = this.addRenderableWidget(Ui.button(this.x(this.listLeft() + width + 3), this.y(SEARCH_TOP),
                18, 18, Component.literal("×"), () -> search.setValue("")));
        clear.setTooltip(Tooltip.create(label));
        clear.active = !this.query.isEmpty();
        search.setResponder(value -> {
            clear.active = !value.isEmpty();
            this.applySearch(value, 0);
        });
    }

    // Reuse the visible slots so typing never recreates the edit box or moves its caret.
    private void applySearch(String value, int offset) {
        this.query = value;
        String needle = value.strip().toLowerCase(Locale.ROOT);
        this.teams = needle.isEmpty() ? this.filtered : this.filtered.stream()
                .filter(team -> team.getName().toLowerCase(Locale.ROOT).contains(needle)).toList();
        this.listTab.setMessage(ComponentBuilder.text("directory.list").append(" (" + this.teams.size() + "/" + this.total + ")"));
        int max = Math.max(0, this.teams.size() - this.pageSize());
        this.scrollbar.setEnabled(!this.filtersOpen && max > 0);
        this.scrollbar.setMaxOffset(max);
        this.scrollbar.setOffset(Math.min(offset, max));
    }

    private void updateRows() {
        for (int i = 0; i < this.rows.size(); i++) {
            Button row = this.rows.get(i);
            row.visible = i + this.scrollbar.getOffset() < this.teams.size();
            row.active = row.visible;
            if (row.visible) {
                row.setWidth(this.rowWidth());
                row.setMessage(Component.literal(this.teamAt(i).getName()));
            }
        }
    }

    private void showFilters(boolean open) {
        this.filtersOpen = open;
        this.rebuildWidgets();
    }

    private void applyFilters() {
        this.scrollbar.setOffset(0);
        this.rebuildWidgets();
    }

    private int filterStep() {
        return (this.listBottom() - SEARCH_TOP - 14) / 6;
    }

    private void addFilters() {
        int step = this.filterStep();
        int half = (this.listWidth() - 4) / 2;
        this.addToggle(SEARCH_TOP, ComponentBuilder.text("filter.visits"), this.visitsOnly, () -> this.visitsOnly = !this.visitsOnly);
        this.addToggle(SEARCH_TOP + step, ComponentBuilder.text("filter.join_requests"), this.requestsOnly, () -> this.requestsOnly = !this.requestsOnly);
        this.addToggle(SEARCH_TOP + 2 * step, ComponentBuilder.text("filter.empty_teams"), this.hideEmpty, () -> this.hideEmpty = !this.hideEmpty);
        int sortTop = SEARCH_TOP + 3 * step + 14;
        for (SortOrder order : SortOrder.values()) {
            int index = order.ordinal();
            this.addRenderableWidget(Ui.segment(this.x(this.listLeft() + (half + 4) * (index % 2)),
                    this.y(sortTop + step * (index / 2)), half, step - 2,
                    order.getName(), this.sortOrder == order, () -> {
                        this.sortOrder = order;
                        this.applyFilters();
                    }));
        }
        this.addToggle(sortTop + 2 * step, ComponentBuilder.button("filter.invert"), this.invertSort, () -> this.invertSort = !this.invertSort);
    }

    private void addToggle(int y, Component label, boolean value, Runnable change) {
        this.addRenderableWidget(Ui.toggle(this.x(this.listLeft()), this.y(y), this.listWidth(), this.filterStep() - 2, label, value, () -> {
            change.run();
            this.applyFilters();
        }));
    }

    private void addActions(Player player) {
        int invites = this.playerTeam == null ? this.data.getInvites(player).size() : 0;
        int actionRows = this.split() && (this.playerTeam != null || invites > 0) ? 3 : 2;
        int width = this.actionWidth();
        int half = (width - 4) / 2;
        int height = this.actionHeight();
        int bottom = this.ySize - 10 - height;
        this.actionTop = bottom - (actionRows - 1) * (height + 4);
        if (this.playerTeam == null) {
            this.yourTeamButton = null;
            this.teleportHome = null;
            Button create = this.addRenderableWidget(Ui.primary(this.x(10), this.y(this.actionTop), invites > 0 && !this.split() ? half : width, height,
                    ComponentBuilder.text("directory.create"), CreateTeamScreen::open));
            create.setTooltip(Tooltip.create(OPEN_NEW_SCREEN));
            create.active = PermissionBridge.has(player, PermissionBridge.Node.CREATE);
            if (invites > 0) {
                this.addRenderableWidget(Ui.button(this.x(this.split() ? 10 : 14 + half), this.y(this.actionTop + (this.split() ? height + 4 : 0)),
                        this.split() ? width : width - half - 4, height,
                        ComponentBuilder.button("review_invites").append(" (" + invites + ")"), HandleInvitationsScreen::open))
                        .setTooltip(Tooltip.create(OPEN_NEW_SCREEN));
            }
        } else {
            if (this.split()) {
                this.addRenderableWidget(new Button(this.x(10), this.y(TOP), width, this.actionTop - TOP - 5,
                        Component.literal(this.playerTeam.getName()), b -> this.openTeam(this.playerTeam), narration -> narration.get()) {
                    @Override
                    public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                        hoveredLevel = this.isHovered() && overLevel(mouseY);
                        renderIslandCard(g, this.isHoveredOrFocused());
                        if (this.isHovered() && !hoveredLevel) hoveredTeam = playerTeam;
                    }

                    @Override
                    public void onClick(double x, double y) {
                        if (overLevel(y)) minecraft.setScreen(new IslandScoreScreen(playerTeam, AllTeamsScreen.this));
                        else super.onClick(x, y);
                    }
                });
            }
            Component label = this.split() ? ComponentBuilder.text("directory.manage")
                    : ComponentBuilder.text("your_team").append(" ").append(this.playerTeam.getName());
            this.yourTeamButton = this.addRenderableWidget(Ui.primary(this.x(10), this.y(this.actionTop), width, height,
                    label, () -> this.minecraft.setScreen(new TeamEditScreen(this.playerTeam, this))));
            this.teleportHome = this.addRenderableWidget(Ui.button(this.x(10), this.y(this.actionTop + height + 4), this.split() ? width : half, height,
                    ComponentBuilder.button("teleport_home"), () -> SkyBlock.getNetwork().teleportToTeam(this.playerTeam, SkyMeta.TeleportType.HOME)));
        }
        boolean full = this.split() || this.playerTeam == null;
        this.teleportSpawn = this.addRenderableWidget(Ui.button(this.x(full ? 10 : 14 + half), this.y(bottom), full ? width : width - half - 4, height,
                ComponentBuilder.button(!this.split() && full ? "teleport_spawn_long" : "teleport_spawn"), () -> SkyBlock.getNetwork().teleportToSpawn()));
        this.updateTeleports(player);
    }

    private int rowWidth() {
        return this.listWidth() - (this.scrollbar.isEnabled() ? 16 : 0);
    }

    private Team teamAt(int slot) {
        return this.teams.get(this.scrollbar.getOffset() + slot);
    }

    private void addTeamRow(int slot) {
        int available = this.listBottom() - ROWS_TOP;
        int start = slot * available / this.pageSize();
        int end = (slot + 1) * available / this.pageSize();
        Button row = new Button(this.x(this.listLeft()), this.y(ROWS_TOP + start), this.rowWidth(), end - start - 2,
                Component.empty(), ignored -> this.openTeam(this.teamAt(slot)), narration -> narration.get()) {
            @Override
            public void renderWidget(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                Team team = teamAt(slot);
                Ui.row(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.isHoveredOrFocused());
                int y = this.getY() + (this.getHeight() - 8) / 2;
                int color = team.isEmpty() ? Ui.theme().danger() : team == playerTeam ? Ui.theme().accent() : Ui.theme().text();
                Ui.text(g, team.getName(), this.getX() + 6, y, this.getWidth() - 72, color);
                Ui.center(g, Integer.toString(team.getPlayers().size()), this.getX() + this.getWidth() - 66, y, 66, Ui.theme().muted());
                if (this.isHovered()) hoveredTeam = team;
            }
        };
        this.rows.add(this.addRenderableWidget(row));
    }

    private void openTeam(Team team) {
        if (PermissionBridge.canView(this.minecraft.player, team)) {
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
        this.hoveredLevel = false;
        if (this.split() && this.playerTeam == null) this.renderIslandCard(g, false);
        int left = this.x(this.listLeft());
        if (this.filtersOpen) {
            Ui.text(g, SORT_BY.getString(), left + 6, this.y(SEARCH_TOP + 3 * this.filterStep() + 2),
                    this.listWidth() - 12, Ui.theme().muted());
        } else if (this.teams.isEmpty()) {
            int middle = this.y((ROWS_TOP + this.listBottom()) / 2);
            Ui.icon(g, "quests", left + (this.listWidth() - 40) / 2, middle - 29, 40);
            Ui.center(g, EMPTY.getString(), left, middle + 16, this.listWidth(), Ui.theme().muted());
        } else {
            Ui.center(g, MEMBERS.getString(), left + this.rowWidth() - 66, this.y(SEARCH_TOP + 5),
                    66, Ui.theme().muted());
            if (this.scrollbar.isEnabled()) this.scrollbar.render(g, mouseX, mouseY, partialTick);
        }
    }

    private String islandLevelText() {
        long hundredths = SyncIslandLevel.current(this.playerTeam.getId());
        return IslandLevelText.format(hundredths, this.minecraft.getLanguageManager().getSelected());
    }

    private boolean overLevel(double mouseY) {
        String line = ISLAND_LEVEL.getString() + " · " + this.islandLevelText();
        int height = this.font.width(line) > this.actionWidth() - 12 ? 32 : 20;
        return mouseY >= this.y(this.actionTop - 5 - height);
    }

    private void renderIslandCard(GuiGraphics g, boolean highlight) {
        int left = this.x(10);
        int width = this.actionWidth();
        int height = this.actionTop - TOP - 5;
        int textWidth = width - 12;
        boolean solo = this.playerTeam == null;
        String title = solo ? this.minecraft.player.getGameProfile().getName() : this.playerTeam.getName();
        String subtitle = solo ? ComponentBuilder.text("directory.no_team").getString() : ISLAND_LEVEL.getString();
        String secondLine = null;
        if (!solo) {
            String level = this.islandLevelText();
            String combined = subtitle + " · " + level;
            if (this.font.width(combined) <= textWidth) subtitle = combined;
            else secondLine = level;
        }

        int titleTop = height - (secondLine == null ? 30 : 42);
        int size = Math.min(width - 16, titleTop - 8);
        Ui.row(g, left, this.y(TOP), width, height, highlight);
        Ui.icon(g, solo ? "spawn" : "home", left + (width - size) / 2, this.y(TOP + (titleTop - size) / 2), size);
        Ui.center(g, title, left + 6, this.y(TOP + titleTop), textWidth, Ui.theme().text());
        int color = this.hoveredLevel ? Ui.theme().accent() : Ui.theme().muted();
        if (secondLine == null) {
            Ui.center(g, subtitle, left + 6, this.y(TOP + titleTop + 14), textWidth, color);
        } else {
            int lineWidth = Math.max(textWidth, Math.max(this.font.width(subtitle), this.font.width(secondLine)));
            float scale = (float) textWidth / lineWidth;
            g.pose().pushPose();
            g.pose().translate(left + 6, this.y(TOP + titleTop + 14), 0);
            g.pose().scale(scale, scale, 1);
            Ui.center(g, subtitle, 0, 0, lineWidth, color);
            Ui.center(g, secondLine, 0, 12, lineWidth, color);
            g.pose().popPose();
        }
    }

    @Override
    public void renderForeground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (this.hoveredLevel) {
            g.renderTooltip(this.font, ComponentBuilder.text("score.open"), mouseX, mouseY);
            return;
        }
        if (this.yourTeamButton != null) {
            boolean focused = !this.split() && this.yourTeamButton.isFocused() && this.minecraft.getLastInputType().isKeyboard();
            if (focused || this.yourTeamButton.isHovered()) {
                this.renderTeamTooltip(g, focused ? this.yourTeamButton.getX() : mouseX,
                        focused ? this.yourTeamButton.getY() : mouseY, this.playerTeam, !this.split());
                return;
            }
        }
        if (this.hoveredTeam != null) this.renderTeamTooltip(g, mouseX, mouseY, this.hoveredTeam, false);
    }

    private void renderTeamTooltip(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, @Nonnull Team team, boolean showLevel) {
        Component title = Component.literal(team.getName());
        List<Component> textLines = showLevel
                ? List.of(title, ISLAND_LEVEL.copy().append(" · ").append(this.islandLevelText()), CLICK_ME)
                : List.of(title, CLICK_ME);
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
        if (keyCode == GLFW.GLFW_KEY_F && hasControlDown()) {
            if (this.filtersOpen) this.showFilters(false);
            this.setFocused(this.searchBox);
            this.searchBox.moveCursorToEnd(false);
            this.searchBox.setHighlightPos(0);
            return true;
        }
        return this.scrollbar.pageKey(keyCode, this.pageSize()) || super.keyPressed(keyCode, scanCode, modifiers);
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

    @Override
    public void tick() {
        super.tick();
        if (this.minecraft.level == null || this.minecraft.player == null) return;
        SkyblockSavedData snapshot = SkyblockSavedData.get(this.minecraft.level);
        if (snapshot != this.data && snapshot.getSpawnOption().isPresent()) {
            boolean searching = !this.filtersOpen && this.getFocused() == this.searchBox;
            int cursor = this.searchBox == null ? 0 : this.searchBox.getCursorPosition();
            this.rebuildWidgets();
            if (searching) {
                this.setFocused(this.searchBox);
                this.searchBox.moveCursorTo(cursor, false);
            }
        } else {
            this.updateTeleports(this.minecraft.player);
        }
    }

    private void updateTeleports(Player player) {
        if (this.teleportHome != null) {
            updateTeleport(player, this.teleportHome, SkyMeta.TeleportType.HOME);
        }
        updateTeleport(player, this.teleportSpawn, SkyMeta.TeleportType.SPAWN);
    }

    static void updateTeleport(Player player, Button button, SkyMeta.TeleportType type) {
        var permission = switch (type) {
            case HOME -> PermissionManager.Permission.TELEPORT_HOME;
            case SPAWN -> PermissionManager.Permission.TELEPORT_TO_SPAWN;
            case VISIT -> PermissionManager.Permission.TELEPORT_TO_VISITING_ISLAND;
        };
        button.active = PermissionBridge.INSTANCE.hasPermission(player, permission);
        if (!button.active) {
            button.setTooltip(Tooltip.create(switch (type) {
                case HOME -> SkyComponents.DISABLED_TELEPORT_HOME;
                case SPAWN -> SkyComponents.DISABLED_TELEPORT_SPAWN;
                case VISIT -> SkyComponents.DISABLED_TEAM_VISIT;
            }));
            return;
        }
        if (PermissionBridge.INSTANCE.mayBypassLimitation(player)) {
            button.setTooltip(null);
            return;
        }
        var times = SyncTeleportTimes.current();
        long now = player.level().getGameTime();
        long pending = times.pendingSeconds(now);
        long cooldown = times.cooldownTicks(type, now);
        button.active = pending == 0 && cooldown == 0;
        if (pending > 0) {
            button.setTooltip(Tooltip.create(ComponentBuilder.text("teleport_wait", pending)));
        } else if (cooldown > 0) {
            button.setTooltip(Tooltip.create(SkyComponents.ERROR_COOLDOWN.apply(RandomUtility.formattedCooldown(cooldown))));
        } else {
            button.setTooltip(times.delayTicks() > 0
                    ? Tooltip.create(ComponentBuilder.text("teleport_delay", times.delaySeconds())) : null);
        }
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
