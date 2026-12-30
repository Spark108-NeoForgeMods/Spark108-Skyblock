package ru.spark108.skyblock.gui.client.screen.info;

import ru.spark108.skyblock.config.common.PermissionsConfig;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.util.RandomUtility;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nonnull;

public class TeamInfoScreen extends BaseScreen {

    private static final MutableComponent CONFIG_SELF_MANAGEMENT = SkyComponents.DISABLED_JOIN_REQUEST;
    private static final MutableComponent TEAM_JOIN_REQUESTS = SkyComponents.DISABLED_TEAM_JOIN_REQUEST;
    private static final MutableComponent CONFIG_ALLOW_VISITS = SkyComponents.DISABLED_TEAM_VISIT;
    private static final MutableComponent TEAM_ALLOW_VISITS = SkyComponents.DISABLED_VISIT_TEAM;
    private static final MutableComponent USER_HAS_TEAM = SkyComponents.ERROR_USER_HAS_TEAM;
    private static final MutableComponent VISIT_TEAM = ComponentBuilder.text("visit_team");
    private static final MutableComponent REQUEST_TO_JOIN = ComponentBuilder.text("request_to_join");
    private static final MutableComponent REQUESTED_TO_JOIN = ComponentBuilder.text("requested_to_join").withStyle(ChatFormatting.GREEN);

    private Team team;
    private final BaseScreen prev;
    private Button visitButton;

    public TeamInfoScreen(Team team, BaseScreen prev) {
        super(Component.literal(team.getName()), 308, 85);
        this.team = team;
        this.prev = prev;
    }

    @Override
    protected void initContent() {
        Button joinButton = Button.builder(this.alreadySentJoinRequest() ? REQUESTED_TO_JOIN : REQUEST_TO_JOIN, button -> SkyBlock.getNetwork().requestToJoinTeam(this.team))
                .bounds(this.x(10), this.y(30), 142, 20)
                .build(Ui::button);
        //noinspection DataFlowIssue
        if (this.team.policy().banned().contains(this.minecraft.player.getUUID())) {
            joinButton.setTooltip(Tooltip.create(TEAM_JOIN_REQUESTS));
        } else if (SkyblockSavedData.get(Minecraft.getInstance().level).hasPlayerTeam(this.minecraft.player)) {
            joinButton.setTooltip(Tooltip.create(USER_HAS_TEAM));
        } else if (!PermissionBridge.INSTANCE.hasPermission(this.minecraft.player, PermissionManager.Permission.TEAM_HANDLE_JOIN_REQUESTS)) {
            joinButton.setTooltip(Tooltip.create(CONFIG_SELF_MANAGEMENT));
        } else if (!this.team.allowsJoinRequests()) {
            joinButton.setTooltip(Tooltip.create(TEAM_JOIN_REQUESTS));
        }

        joinButton.active = !this.team.policy().banned().contains(this.minecraft.player.getUUID()) && PermissionBridge.INSTANCE.hasPermission(this.minecraft.player, PermissionManager.Permission.TEAM_HANDLE_JOIN_REQUESTS) && this.team.allowsJoinRequests() && !this.alreadySentJoinRequest() && !SkyblockSavedData.get(Minecraft.getInstance().level).hasPlayerTeam(this.minecraft.player);
        this.addRenderableWidget(joinButton);

        this.visitButton = Button.builder(VISIT_TEAM, button -> SkyBlock.getNetwork().teleportToTeam(this.team, SkyMeta.TeleportType.VISIT))
                .bounds(this.x(156), this.y(30), 142, 20)
                .build(Ui::button);
        //noinspection DataFlowIssue
        if (!PermissionBridge.INSTANCE.mayBypassLimitation(this.minecraft.player)) {
            if (!PermissionBridge.INSTANCE.hasPermission(this.minecraft.player, PermissionManager.Permission.TELEPORT_TO_VISITING_ISLAND)) {
                this.visitButton.setTooltip(Tooltip.create(CONFIG_ALLOW_VISITS));
            } else if (!PermissionBridge.canVisit(this.minecraft.player, this.team)) {
                this.visitButton.setTooltip(Tooltip.create(TEAM_ALLOW_VISITS));
            }
        }
        this.visitButton.active = PermissionBridge.INSTANCE.hasPermission(this.minecraft.player, PermissionManager.Permission.TELEPORT_TO_VISITING_ISLAND) && PermissionBridge.canVisit(this.minecraft.player, this.team);
        this.addRenderableWidget(this.visitButton);

        this.addRenderableWidget(Button.builder(PREV_SCREEN_COMPONENT, button -> Minecraft.getInstance().setScreen(this.prev))
                .bounds(this.x(10), this.y(55), 288, 20)
                .build(Ui::button));
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTitle(guiGraphics);
    }

    @Override
    public void tick() {
        super.tick();

        ClientLevel level = Minecraft.getInstance().level;
        //noinspection DataFlowIssue
        SkyblockSavedData data = SkyblockSavedData.get(level);
        Player player = this.minecraft.player;
        Team snapshot = data.getTeam(this.team.getId());
        if (snapshot == null || snapshot.hasPlayer(player)) {
            this.minecraft.setScreen(this.prev);
            return;
        }
        if (snapshot != this.team) {
            this.team = snapshot;
            this.rebuildWidgets();
        }

        if (!PermissionBridge.canVisit(player, this.team)) {
            this.visitButton.setTooltip(Tooltip.create(TEAM_ALLOW_VISITS));
            this.visitButton.active = false;
            return;
        }

        if (PermissionBridge.INSTANCE.mayBypassLimitation(player)) {
            this.visitButton.setTooltip(null);
            this.visitButton.active = true;
            return;
        }

        if (!PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.TELEPORT_TO_VISITING_ISLAND)) {
            return;
        }

        SkyMeta metaInfo = data.getOrCreateMetaInfo(player);
        if (metaInfo.canTeleport(SkyMeta.TeleportType.VISIT, level.getGameTime())) {
            this.visitButton.setTooltip(null);
            this.visitButton.active = true;
            return;
        }

        this.visitButton.setTooltip(Tooltip.create(SkyComponents.ERROR_COOLDOWN.apply(
                RandomUtility.formattedCooldown(PermissionsConfig.Teleports.Cooldowns.visitCooldown - (level.getGameTime() - metaInfo.getLastTeleport(SkyMeta.TeleportType.VISIT)))
        )));
        this.visitButton.active = false;
    }

    private boolean alreadySentJoinRequest() {
        LocalPlayer player = this.minecraft.player;

        return player != null && this.team.getJoinRequests().contains(player.getUUID());
    }
}
