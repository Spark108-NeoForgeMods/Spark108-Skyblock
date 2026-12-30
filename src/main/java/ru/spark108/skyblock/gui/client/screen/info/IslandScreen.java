package ru.spark108.skyblock.gui.client.screen.info;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.config.ClientConfig;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.permissions.PermissionBridge.Node;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import ru.spark108.skyblock.gui.client.ui.UiEditBox;
import net.minecraft.client.gui.components.Tooltip;
import ru.spark108.skyblock.gui.client.screen.notification.YouSureScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import ru.spark108.skyblock.client.GameProfileCache;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.protection.IslandAccess;
import ru.spark108.skyblock.protection.IslandPolicy;
import ru.spark108.skyblock.world.IslandWorldSettings;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Only the server changes island policy. The client always displays the last synchronized snapshot. */
final class IslandScreen extends IslandMenu {

    private static final List<List<String>> RULES = List.of(
            List.of("pvp", "explosions", "mob_griefing", "fire_spread", "hostile_spawns", "peaceful_spawns", "member_invites"),
            List.of("guest_doors", "guest_controls", "guest_pickup", "guest_drop", "guest_flight"),
            List.of("trusted_build", "trusted_containers", "trusted_machines", "trusted_entities", "trusted_buckets", "trusted_pickup", "trusted_drop")
    );
    private static final List<String> SECTIONS = List.of("island", "guests", "trusted");
    private static final List<String> LISTS = List.of("trusted", "banned", "transfer");
    private static final List<String> WORLD_SECTIONS = List.of("climate", "biome");
    private static final Pattern TARGET = Pattern.compile("[a-zA-Z0-9_]{3,16}|[a-fA-F0-9]{8}(?:-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}");
    private static final int PAGE_SIZE = 5;

    private final TeamEditScreen parent;
    private Tab tab;
    private int section;
    private int page;
    private List<UUID> entries = List.of();
    private int pageCount;
    private int waitingTicks;
    private int territoryRows;
    private String input = "";
    @Nullable private ResourceLocation worldDimension;
    @Nullable private BiomePicker biomePicker;

    IslandScreen(Team team, TeamEditScreen parent, Tab initialTab) {
        super(team);
        this.parent = parent;
        this.tab = initialTab;
    }

    private static MutableComponent label(String key, Object... args) {
        return ComponentBuilder.text("protection." + key, args);
    }

    @Override
    protected void initContent() {
        Team latest = SkyblockSavedData.get(this.minecraft.level).getTeam(this.team.getId());
        if (latest != null) this.team = latest;
        if (this.biomePicker != null) this.page = this.biomePicker.page();
        if (this.tab == Tab.ACCESS) {
            if (!this.hasAccessTab()) this.tab = Tab.TERRITORY;
            else if (!this.canEdit(Node.ACCESS)) this.section = 2;
            else if (this.section == 2 && !this.canEdit(Node.TRANSFER)) this.section = 0;
        }
        this.worldDimension = this.islandDimension();
        this.biomePicker = null;
        this.addTabs(this.tab, target -> {
            if (target == Tab.TEAM) this.onClose();
            else {
                this.tab = target;
                this.selectSection(0);
            }
        });
        List<String> sections = switch (this.tab) {
            case TEAM, TERRITORY -> List.of();
            case SETTINGS -> SECTIONS;
            case WORLD -> this.worldDimension == null ? List.of() : WORLD_SECTIONS;
            case ACCESS -> LISTS;
        };
        for (int i = 0; i < sections.size(); i++) {
            int target = i;
            this.addRenderableWidget(Ui.segment(grid.x(i, sections.size()), grid.top(), grid.columnWidth(i, sections.size()), grid.rowHeight(0),
                    label(sections.get(i)), this.section == i, () -> this.selectSection(target)))
                    .active = this.tab != Tab.ACCESS || this.canEdit(i == 2 ? Node.TRANSFER : Node.ACCESS);
        }
        int back = grid.left();
        if (this.tab == Tab.TERRITORY) {
            boolean readable = PermissionBridge.canView(this.minecraft.player, this.team);
            var policy = this.team.policy();
            boolean owner = policy.isOwner(this.minecraft.player.getUUID());
            this.territoryRows = territoryRows(policy);
            int y = territoryY(7, this.territoryRows);
            int height = territoryY(8, this.territoryRows) - y - grid.gap();
            int width = this.expansionWidth();
            Button expand = this.addRenderableWidget(Ui.button(grid.right() - width, y, width, height,
                    ComponentBuilder.text("expansion.open"),
                    () -> this.minecraft.setScreen(new IslandExpansionScreen(this.team, this))));
            boolean separate = SkyblockSavedData.get(this.minecraft.level).hasSeparateIslandWorlds();
            expand.active = readable && owner && separate && policy.radius() > 0;
            if (!expand.active) expand.setTooltip(Tooltip.create(ComponentBuilder.text(
                    !separate ? "expansion.shared" : owner ? "expansion.unlimited" : "expansion.owner")));
            int limits = grid.left() + grid.width() * 2 / 5;
            back = grid.left() + grid.width() * 3 / 4;
            this.addRenderableWidget(Ui.primary(grid.left(), grid.y(8), limits - grid.left() - 4, grid.rowHeight(8),
                    label("show"), this::showBorders))
                    .active = readable && this.team.policy().radius() > 0;
            this.button(limits, 8, back - limits - 4, label("limits"),
                    () -> this.minecraft.setScreen(new IslandLimitsScreen(this.team, this)))
                    .active = readable;
        }
        if (this.tab == Tab.SETTINGS) this.addSettings();
        if (this.tab == Tab.WORLD && this.worldDimension != null) {
            IslandWorldSettings settings = this.team.worldSettings(this.worldDimension);
            if (this.section == 0) this.addClimate(settings);
            else this.addBiomes(settings);
        }
        if (this.tab == Tab.ACCESS) {
            this.addAccessControls();
            back = grid.x(1, 2);
            this.addRenderableWidget(Ui.danger(grid.left(), grid.y(8), grid.columnWidth(0, 2), grid.rowHeight(8),
                    label("eject"), () -> this.confirm(label("confirm_eject"), "eject", ""))).active = this.canEdit(Node.ACCESS) && this.waitingTicks == 0;
        }
        this.button(back, 8, grid.right() - back, PREV_SCREEN_COMPONENT, this::onClose);
    }

    private Button button(int x, int row, int width, Component text, Runnable click) {
        return this.addRenderableWidget(Ui.button(x, grid.y(row), width, grid.rowHeight(row), text, click));
    }

    private void selectSection(int index) {
        this.section = index;
        this.biomePicker = null;
        this.page = 0;
        this.input = "";
        this.rebuildWidgets();
    }

    private void addSettings() {
        var keys = RULES.get(this.section);
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            boolean value = this.team.policy().enabled(key);
            Button button = this.addRenderableWidget(Ui.toggle(grid.left(), grid.y(i + 1), grid.width(), grid.rowHeight(i + 1),
                    label(key), value, () -> this.send("toggle", key, !value)));
            button.active = this.canEdit(Node.PROTECTION) && this.waitingTicks == 0;
            if (!button.active) button.setTooltip(Tooltip.create(label(this.canEdit(Node.PROTECTION) ? "saving" : "owner_only")));
        }
    }

    @Nullable
    private ResourceLocation islandDimension() {
        if (this.minecraft.level == null) return null;
        ResourceLocation id = this.minecraft.level.dimension().location();
        return this.team.getId().equals(IslandAccess.islandId(id)) ? id : null;
    }

    private void sendWorld(String action, String value) {
        if (!this.canEdit(Node.WORLD) || this.waitingTicks != 0 || this.worldDimension == null
                || !this.worldDimension.equals(this.islandDimension())) return;
        if (action.equals("time") || action.equals("reset")) this.input = "";
        this.waitingTicks = 60;
        SkyBlock.getNetwork().changeIslandWorld(this.team.getId(), this.worldDimension, action, value);
        this.rebuildWidgets();
    }

    private void addClimate(IslandWorldSettings settings) {
        boolean edit = this.canEdit(Node.WORLD) && this.waitingTicks == 0;
        var type = this.minecraft.level.dimensionType();
        if (!type.hasFixedTime()) {
            List<String> presets = List.of("day", "noon", "night", "midnight");
            int[] ticks = {1000, 6000, 13000, 18000};
            for (int i = 0; i < presets.size(); i++) {
                String preset = presets.get(i);
                boolean selected = settings.time() == ticks[i];
                this.addRenderableWidget(Ui.segment(grid.x(i, 4), grid.y(2), grid.columnWidth(i, 4), grid.rowHeight(2),
                        label(preset), selected, () -> this.sendWorld("time", preset))).active = edit;
            }
            var time = new UiEditBox(this.font, grid.left(), grid.y(3), grid.columnWidth(0, 2), grid.rowHeight(3), label("ticks"));
            time.setMaxLength(5);
            time.setFilter(s -> s.matches("[0-9]{0,5}"));
            time.setHint(label("ticks"));
            time.setEditable(edit);
            Button apply = this.addRenderableWidget(Ui.primary(grid.x(2, 4), grid.y(3), grid.columnWidth(2, 4), grid.rowHeight(3),
                    label("apply"), () -> this.sendWorld("time", time.getValue())));
            time.setResponder(value -> {
                this.input = value;
                int tick = value.isEmpty() ? -1 : Integer.parseInt(value);
                apply.active = edit && tick >= 0 && tick < 24000 && tick != settings.time();
            });
            time.setValue(this.input);
            this.addRenderableWidget(time);
            this.button(grid.x(3, 4), 3, grid.columnWidth(3, 4), label("reset"), () -> this.sendWorld("time", "reset"))
                    .active = edit && settings.time() >= 0;
        }
        if (type.hasSkyLight() && !type.hasCeiling()) {
            List<String> options = List.of("clear", "rain", "thunder", "reset");
            for (int i = 0; i < options.size(); i++) {
                String weather = options.get(i);
                boolean selected = settings.weather().equals(weather);
                this.addRenderableWidget(Ui.segment(grid.x(i, 4), grid.y(5), grid.columnWidth(i, 4), grid.rowHeight(5),
                        label(weather), selected, () -> this.sendWorld("weather", weather))).active = edit;
            }
        }
        ResourceLocation dimension = this.minecraft.level.dimension().location();
        this.addRenderableWidget(Ui.danger(grid.left(), grid.y(7), grid.width(), grid.rowHeight(7),
                label("reset_world"), () -> this.minecraft.pushGuiLayer(
                new YouSureScreen(this, List.of(label("reset_world_confirm"), label("reset_world_info")), () -> {
                    this.minecraft.popGuiLayer();
                    if (dimension.equals(this.worldDimension)) this.sendWorld("reset", "");
                }))))
                .active = edit && !IslandWorldSettings.DEFAULT.equals(settings);
    }

    private void addBiomes(IslandWorldSettings settings) {
        boolean edit = this.canEdit(Node.WORLD) && this.waitingTicks == 0;
        this.button(grid.x(2, 3), 2, grid.columnWidth(2, 3), label("reset"), () -> this.sendWorld("biome", "reset"))
                .active = edit && settings.biome() != null;
        this.biomePicker = new BiomePicker(this.font, grid,
                this.minecraft.level.registryAccess().registryOrThrow(Registries.BIOME).keySet(), settings.biome(),
                edit, id -> this.sendWorld("biome", id.toString()), this::addRenderableWidget);
        var search = new UiEditBox(this.font, grid.left(), grid.y(2), grid.x(2, 3) - grid.left() - 4, grid.rowHeight(2), label("find_biome"));
        search.setMaxLength(256);
        search.setHint(label("find_biome"));
        search.setValue(this.input);
        this.biomePicker.filter(this.input, this.page);
        search.setResponder(value -> {
            this.input = value;
            this.biomePicker.filter(value, 0);
        });
        this.addRenderableWidget(search);
    }

    private void addAccessControls() {
        IslandPolicy policy = this.team.policy();
        var ids = switch (this.section) {
            case 0 -> policy.trusted();
            case 1 -> policy.banned();
            default -> this.team.getPlayers();
        };
        this.entries = ids.stream().filter(id -> !policy.isOwner(id))
                .sorted(Comparator.comparing(this::playerName, String.CASE_INSENSITIVE_ORDER)).toList();
        this.pageCount = Math.max(1, (this.entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        this.page = Math.clamp(this.page, 0, this.pageCount - 1);
        if (this.section != 2) {
            var name = new UiEditBox(this.font, grid.left(), grid.y(1), grid.x(2, 3) - grid.left() - 4, grid.rowHeight(1), label("target"));
            name.setMaxLength(36);
            name.setHint(label("target"));
            String action = this.section == 0 ? "trust" : "ban";
            Button add = this.addRenderableWidget(Ui.primary(grid.x(2, 3), grid.y(1), grid.columnWidth(2, 3), grid.rowHeight(1),
                    label(action), () -> this.send(action, name.getValue().trim(), false)));
            name.setResponder(value -> {
                this.input = value;
                add.active = this.waitingTicks == 0 && TARGET.matcher(value.trim()).matches();
            });
            name.setValue(this.input);
            this.addRenderableWidget(name);
        }
        for (int i = 0; i < PAGE_SIZE && this.page * PAGE_SIZE + i < this.entries.size(); i++) {
            UUID id = this.entries.get(this.page * PAGE_SIZE + i);
            String action = switch (this.section) {
                case 0 -> "untrust";
                case 1 -> "unban";
                default -> "transfer";
            };
            Button button = this.button(grid.x(2, 3), i + 2, grid.columnWidth(2, 3), label(action), () -> {
                if (this.section == 2) this.confirm(label("confirm_transfer", this.playerName(id)), action, id.toString());
                else this.send(action, id.toString(), false);
            });
            button.setTooltip(Tooltip.create(Component.literal(id.toString())));
            button.active = this.waitingTicks == 0;
        }
        if (this.pageCount > 1) {
            this.button(grid.left(), 7, grid.columnWidth(0, 5), Component.literal("<"),
                    () -> this.movePage(-1)).active = this.page > 0;
            this.button(grid.x(4, 5), 7, grid.columnWidth(4, 5), Component.literal(">"),
                    () -> this.movePage(1)).active = this.page + 1 < this.pageCount;
        }
    }

    private boolean movePage(int delta) {
        if (this.biomePicker != null) {
            this.biomePicker.movePage(delta);
            return true;
        }
        if (this.tab != Tab.ACCESS || this.pageCount <= 1) return false;
        int next = Math.clamp(this.page + delta, 0, this.pageCount - 1);
        if (next != this.page) {
            boolean typing = this.getFocused() instanceof UiEditBox;
            this.page = next;
            this.rebuildWidgets();
            if (typing) this.children().stream().filter(UiEditBox.class::isInstance).findFirst().ifPresent(this::setFocused);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_PAGE_UP && this.movePage(-1)) return true;
        if (keyCode == GLFW.GLFW_KEY_PAGE_DOWN && this.movePage(1)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && mouseX >= grid.left() && mouseX < grid.right()
                && mouseY >= grid.y(1) && mouseY < grid.y(8) && this.movePage(scrollY > 0 ? -1 : 1)) return true;
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void confirm(Component question, String action, String argument) {
        this.minecraft.pushGuiLayer(new YouSureScreen(this, List.of(question, label("confirm_notice")), () -> {
            this.minecraft.popGuiLayer();
            this.send(action, argument, false);
        }));
    }

    private void showBorders() {
        var player = this.minecraft.player;
        if (player == null || !PermissionBridge.canView(player, this.team)) return;
        this.minecraft.setScreen(null);
        SkyBlock.getNetwork().requestIslandBorders(this.team.getId());
    }

    private void send(String action, String argument, boolean enabled) {
        if (this.waitingTicks != 0 || !this.canEdit(PermissionBridge.protectionAction(action))) return;
        this.waitingTicks = 60;
        this.input = "";
        SkyBlock.getNetwork().changeIslandProtection(this.team.getId(), action, argument, enabled);
        this.rebuildWidgets();
    }

    @Override
    public void tick() {
        if (this.minecraft.level == null || this.minecraft.player == null) return;
        Team current = SkyblockSavedData.get(this.minecraft.level).getTeam(this.team.getId());
        if (current == null || !PermissionBridge.canView(this.minecraft.player, current)) {
            this.minecraft.setScreen(new AllTeamsScreen());
        } else if (current != this.team || !Objects.equals(this.worldDimension, this.islandDimension())
                || (this.tab == Tab.TERRITORY && this.territoryRows != territoryRows(current.policy()))) {
            this.team = current;
            this.waitingTicks = 0;
            this.rebuildWidgets();
        } else if (this.waitingTicks > 0 && --this.waitingTicks == 0) {
            this.rebuildWidgets();
        }
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    private String playerName(UUID id) {
        if (id == null) return "—";
        var profile = this.minecraft.player.connection.getPlayerInfo(id);
        if (profile != null) return profile.getProfile().getName();
        String name = GameProfileCache.getName(id);
        return name.isBlank() ? id.toString() : name;
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        this.renderTitle(g);
        switch (this.tab) {
            case TERRITORY -> this.renderTerritory(g);
            case WORLD -> this.renderWorld(g);
            case ACCESS -> {
                if (this.section == 2) this.center(g, label("transfer_hint").getString(), 1);
                if (this.entries.isEmpty()) this.center(g, label("empty").getString(), 4);
                for (int i = 0; i < PAGE_SIZE && this.page * PAGE_SIZE + i < this.entries.size(); i++) {
                    String name = this.playerName(this.entries.get(this.page * PAGE_SIZE + i));
                    int width = grid.x(2, 3) - grid.left() - 4;
                    Ui.row(g, grid.left(), grid.y(i + 2), width, grid.rowHeight(i + 2), false);
                    Ui.text(g, name, grid.left() + 7, grid.textY(i + 2), width - 14, Ui.theme().text());
                }
                if (this.pageCount > 1) this.center(g, (this.page + 1) + " / " + this.pageCount, 7);
            }
        }
    }

    private void center(GuiGraphics g, String text, int row) {
        Ui.center(g, text, grid.left(), grid.textY(row), grid.width(), Ui.theme().text());
    }

    private void illustration(GuiGraphics g, String icon, int top, int bottom) {
        int size = bottom - top - 8;
        Ui.icon(g, icon, grid.left() + (grid.width() - size) / 2, top + 4, size);
    }

    private void renderWorld(GuiGraphics g) {
        if (this.worldDimension == null) {
            this.illustration(g, "spawn", grid.y(1), grid.y(6));
            this.center(g, label("visit_world").getString(), 6);
            return;
        }
        IslandWorldSettings settings = this.team.worldSettings(this.worldDimension);
        if (this.section == 1) {
            String current = settings.biome() == null ? label("natural").getString() : BiomePicker.nameOf(settings.biome());
            this.center(g, label("active_biome", current).getString(), 1);
            if (this.biomePicker != null) {
                Ui.center(g, this.biomePicker.pageText(), grid.x(1, 5), grid.textY(7),
                        grid.x(4, 5) - grid.x(1, 5) - 4, Ui.theme().text());
            }
            return;
        }
        var type = this.minecraft.level.dimensionType();
        int time = settings.time();
        String clock = time < 0 ? label("natural").getString() : String.format(Locale.ROOT, "%02d:%02d (%d)",
                (time / 1000 + 6) % 24, (time % 1000) * 60 / 1000, time);
        this.center(g, (type.hasFixedTime() ? label("fixed_time") : label("time", clock)).getString(), 1);
        String weather = settings.weather().equals("reset") ? "natural" : settings.weather();
        this.center(g, (type.hasSkyLight() && !type.hasCeiling()
                ? label("weather", label(weather)) : label("no_weather")).getString(), 4);
        if (!this.canEdit(Node.WORLD)) this.center(g, label("world_viewer").getString(), 6);
        else if (this.waitingTicks != 0) this.center(g, label("saving").getString(), 6);
    }

    private void renderTerritory(GuiGraphics g) {
        IslandPolicy policy = this.team.policy();
        BlockPos center = this.team.getIsland().getCenter();
        int r = policy.radius();
        int rows = this.territoryRows;
        int offset = r > 0 ? 0 : 4;
        if (offset > 0) this.illustration(g, "home", grid.top(), grid.top() + offset * (grid.y(8) - grid.top()) / rows);
        this.row(g, offset, rows, "owner", this.playerName(policy.owner()));
        this.row(g, offset + 1, rows, "center", center.getX() + ", " + center.getZ());
        this.row(g, offset + 2, rows, "radius", r < 0 ? label("unlimited").getString() : Integer.toString(r));
        if (r > 0) {
            long side = 2L * r;
            this.row(g, 3, rows, "dimensions", side + " × " + side);
            this.row(g, 4, rows, "area", String.format(Locale.ROOT, "%,d", side * side).replace(',', ' '));
            this.row(g, 5, rows, "range_x", (center.getX() - r) + " … " + (center.getX() + r - 1));
            this.row(g, 6, rows, "range_z", (center.getZ() - r) + " … " + (center.getZ() + r - 1));
        }
        int y = territoryY(7, rows);
        int height = territoryY(8, rows) - y - grid.gap();
        int width = grid.width() - this.expansionWidth() - 4;
        int textY = y + (height - 9) / 2;
        Ui.row(g, grid.left(), y, width, height, false);
        Ui.text(g, label("purchased").getString(), grid.left() + 7, textY, width - 77, Ui.theme().text());
        Ui.right(g, "+" + policy.purchasedRadius(), grid.left() + width - 70, textY, 63, Ui.theme().accent());
        int row = 8;
        if (policy.questRadius() > 0) this.row(g, row++, rows, "quest_bonus", "+" + policy.questRadius());
        if (row < rows) this.row(g, row, rows, "grace", ClientConfig.date.format(new Date(policy.graceUntil())));
    }

    private static int territoryRows(IslandPolicy policy) {
        return 8 + (policy.questRadius() > 0 ? 1 : 0) + (policy.graceUntil() > System.currentTimeMillis() ? 1 : 0);
    }

    private int expansionWidth() {
        return Math.min(140, grid.width() * 2 / 5);
    }

    private int territoryY(int row, int rows) {
        return grid.top() + (grid.y(8) - grid.top()) * row / rows;
    }

    private void row(GuiGraphics g, int index, int rows, String key, String value) {
        int y = territoryY(index, rows);
        int h = territoryY(index + 1, rows) - y - grid.gap();
        int split = grid.width() * 2 / 5;
        int labelY = y + (h - 9) / 2;
        Ui.row(g, grid.left(), y, grid.width(), h, false);
        Ui.text(g, label(key).getString(), grid.left() + 7, labelY, split - 10, Ui.theme().muted());
        Ui.right(g, value, grid.left() + split, labelY, grid.width() - split - 7, Ui.theme().accent());
    }
}
