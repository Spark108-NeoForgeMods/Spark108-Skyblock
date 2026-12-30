package ru.spark108.skyblock.gui.client.screen.info;

import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.util.RandomUtility;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.BaseScreen;
import ru.spark108.skyblock.gui.client.screen.edit.EditSpawnsScreen;
import ru.spark108.skyblock.gui.client.screen.edit.InvitablePlayersScreen;
import ru.spark108.skyblock.gui.client.screen.edit.JoinRequestsScreen;
import ru.spark108.skyblock.gui.client.screen.edit.TeamPlayersScreen;
import ru.spark108.skyblock.gui.client.screen.notification.YouSureScreen;
import ru.spark108.skyblock.gui.client.widget.ValidatingEditBox;
import ru.spark108.skyblock.gui.network.handler.EditSpawns;
import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.ToggleButtons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

public class TeamEditScreen extends IslandMenu {

    private static final Component SPAWNS = ComponentBuilder.text("spawns");
    private static final Component MEMBERS = ComponentBuilder.text("members");
    private static final Component REQUESTS = ComponentBuilder.text("requests");
    private static final Component ADD = ComponentBuilder.text("add");
    private static final Component REMOVE = ComponentBuilder.text("remove");
    private static final Component SHOW = ComponentBuilder.text("show");
    private static final Component INVITE = ComponentBuilder.text("invite");
    private static final Component DELETE = ComponentBuilder.button("delete_team");
    private static final Component ALLOW_VISITS = ComponentBuilder.text("allow_visits");
    private static final Component ALLOW_REQUESTS = ComponentBuilder.text("allow_requests");

    private WorldUtil.SpawnDirection direction = WorldUtil.SpawnDirection.SOUTH;
    private final BaseScreen prev;
    private final Random random;
    private ValidatingEditBox posBox;
    private Button addButton;
    private Button removeButton;
    private boolean posValid;

    public TeamEditScreen(Team team, BaseScreen prev) {
        super(team);
        this.prev = prev;
        this.random = new Random();
    }

    @Override
    protected void initContent() {
        var player = this.minecraft.player;
        Team latest = SkyblockSavedData.get(player.level()).getTeam(this.team.getId());
        if (latest != null) this.team = latest;
        boolean canEdit = PermissionBridge.canManage(player, this.team, PermissionBridge.Node.SETTINGS);
        this.addTabs(Tab.TEAM, tab -> this.minecraft.setScreen(new IslandScreen(this.team, this, tab)));
        this.addMembers(canEdit);
        this.addSpawns();
        this.addTeamActions();
    }

    private void addSpawns() {
        this.addRenderableWidget(Button.builder(SHOW, button -> {
                    assert this.minecraft.player != null;
                    if (!this.team.getPossibleSpawns().isEmpty()) {
                        this.minecraft.player.sendSystemMessage(SkyComponents.INFO_SHOW_TEAM_SPAWNS.apply(this.team.getName()));
                    }

                    for (TemplatesConfig.Spawn spawn : this.team.getPossibleSpawns()) {
                        BlockPos pos = spawn.pos();
                        double posX = pos.getX() + 0.5D;
                        double posY = pos.getY() + 0.5D;
                        double posZ = pos.getZ() + 0.5D;

                        // [Vanilla copy]
                        // net.minecraft.client.multiplayer.ClientPacketListener#handleParticleEvent(ClientboundLevelParticlesPacket)
                        for (int i = 0; i < 10; i++) {
                            double offsetX = this.random.nextGaussian() * 0.1;
                            double offsetY = this.random.nextGaussian() * 0.1;
                            double offsetZ = this.random.nextGaussian() * 0.1;
                            double speedX = this.random.nextGaussian() * 10;
                            double speedY = this.random.nextGaussian() * 10;
                            double speedZ = this.random.nextGaussian() * 10;

                            //noinspection ConstantConditions
                            this.minecraft.level.addParticle(ParticleTypes.HAPPY_VILLAGER, false,
                                    posX + offsetX,
                                    posY + offsetY,
                                    posZ + offsetZ,
                                    speedX, speedY, speedZ);
                        }

                        this.minecraft.player.sendSystemMessage(Component.literal(" - ").append(RandomUtility.getFormattedPos(pos)));
                    }
                    this.onClose();
                })
                .bounds(this.x(140), this.y(133), 52, 18)
                .build(Ui::button));

        for (WorldUtil.SpawnDirection direction : WorldUtil.SpawnDirection.values()) {
            this.addRenderableWidget(Ui.segment(this.x(10 + 73 * direction.ordinal()), this.y(154), 69, 18,
                    componentFromDirection(direction), () -> this.direction == direction, () -> this.direction = direction));
        }

        this.addButton = this.addRenderableWidget(Button.builder(ADD, button -> {
                    BlockPos pos = this.getPos();
                    if (this.posValid && pos != null) {
                        SkyBlock.getNetwork().handleEditSpawns(this.team.getId(), EditSpawns.Type.ADD, pos, this.direction);
                    }
                })
                .bounds(this.x(194), this.y(133), 54, 18)
                .build(Ui::button));

        this.removeButton = this.addRenderableWidget(Button.builder(REMOVE, button -> Minecraft.getInstance().setScreen(new EditSpawnsScreen(this.team, this)))
                .tooltip(Tooltip.create(BaseScreen.OPEN_NEW_SCREEN))
                .bounds(this.x(250), this.y(133), 48, 18)
                .build(Ui::button));

        // setValue triggers validation, which needs the action buttons.
        Vec3 pos = Minecraft.getInstance().player.position();
        String posStr = this.posBox != null ? this.posBox.getValue() : (int) pos.x + " " + (int) pos.y + " " + (int) pos.z;
        this.posBox = new ValidatingEditBox(this.font, this.x(10), this.y(133), 126, 18, Component.literal(posStr), this::updatePositionValidation);
        this.posBox.setValue(posStr);
        this.posBox.setMaxLength(Short.MAX_VALUE);
        this.addRenderableWidget(this.posBox);
        this.removeButton.active = PermissionBridge.canManage(this.minecraft.player, this.team, PermissionBridge.Node.EDIT_SPAWNS);
    }

    private void addMembers(boolean canEdit) {
        var player = this.minecraft.player;

        this.addRenderableWidget(Button.builder(SHOW, button -> Minecraft.getInstance().setScreen(new TeamPlayersScreen(this.team, this)))
                .bounds(this.x(10), this.y(60), 94, 18)
                .build(Ui::button));

        Button invite = this.addRenderableWidget(Button.builder(INVITE, button -> Minecraft.getInstance().setScreen(new InvitablePlayersScreen(this.team, this)))
                .bounds(this.x(107), this.y(60), 94, 18)
                .build(Ui::button));

        invite.active = PermissionBridge.canManage(player, this.team, PermissionBridge.Node.INVITES);

        Button requests = this.addRenderableWidget(Button.builder(REQUESTS, button -> Minecraft.getInstance().setScreen(new JoinRequestsScreen(this.team, this)))
                .bounds(this.x(204), this.y(60), 94, 18)
                .build(Ui::button));

        requests.active = PermissionBridge.canManage(player, this.team, PermissionBridge.Node.JOIN_REQUESTS);

        this.addRenderableWidget(Ui.toggle(this.x(10), this.y(80), 288, 18, ALLOW_VISITS,
                () -> this.team.allowsVisits(), () -> ToggleButtons.toggleState(this.team, ToggleButtons.Type.VISITS))).active = canEdit;
        this.addRenderableWidget(Ui.toggle(this.x(10), this.y(99), 288, 18, ALLOW_REQUESTS,
                () -> this.team.allowsJoinRequests(), () -> ToggleButtons.toggleState(this.team, ToggleButtons.Type.JOIN_REQUEST))).active = canEdit;
    }

    private void addTeamActions() {
        var player = this.minecraft.player;
        if (this.team.hasPlayer(Minecraft.getInstance().player)) {
            Button leaveButton = this.addRenderableWidget(Button.builder(ComponentBuilder.button("leave_team"), button -> {
                        Minecraft.getInstance().pushGuiLayer(
                                new YouSureScreen(this, List.of(ComponentBuilder.text("you_sure_leave0"), ComponentBuilder.text("you_sure_leave1")), () -> {
                                    SkyBlock.getNetwork().leaveTeam(Minecraft.getInstance().player);
                                }));
                    })
                    .bounds(this.x(10), this.y(180), 142, 18)
                    .build(Ui::button));
            leaveButton.active = !this.team.policy().isOwner(player.getUUID())
                    && PermissionBridge.INSTANCE.hasPermission(player, PermissionManager.Permission.TEAM_LEAVE);
            if (this.team.policy().isOwner(player.getUUID())) {
                leaveButton.setTooltip(Tooltip.create(ComponentBuilder.text("protection.owner_leave")));
            }
        }

        if (!this.team.hasPlayer(Minecraft.getInstance().player) && PermissionBridge.INSTANCE.mayBypassLimitation(Minecraft.getInstance().player)) {
            this.addRenderableWidget(Button.builder(ComponentBuilder.text("visit_team"), button -> SkyBlock.getNetwork().teleportToTeam(this.team, SkyMeta.TeleportType.VISIT))
                    .bounds(this.x(10), this.y(180), 142, 18)
                    .build(Ui::button)).active = PermissionBridge.canVisit(player, this.team);
        }

        if (PermissionBridge.canManage(player, this.team, PermissionBridge.Node.DELETE)) {
            this.addRenderableWidget(Button.builder(DELETE, button -> Minecraft.getInstance().pushGuiLayer(
                            new YouSureScreen(this, List.of(
                                    ComponentBuilder.text("you_sure_delete0").append(" «" + this.team.getName() + "»?"),
                                    ComponentBuilder.text("you_sure_delete1")
                            ), () -> SkyBlock.getNetwork().deleteTeam(this.team))))
                    .bounds(this.x(156), this.y(180), 142, 18)
                    .build(Ui::button));
        }

        this.addRenderableWidget(Button.builder(PREV_SCREEN_COMPONENT, button -> Minecraft.getInstance().setScreen(this.prev))
                .bounds(this.x(10), this.y(205), 288, 18)
                .build(Ui::button));
    }

    private static Component componentFromDirection(WorldUtil.SpawnDirection direction) {
        return switch (direction) {
            case NORTH -> ComponentBuilder.text("north");
            case SOUTH -> ComponentBuilder.text("south");
            case EAST -> ComponentBuilder.text("east");
            case WEST -> ComponentBuilder.text("west");
        };
    }

    @Override
    public void renderBackground(@Nonnull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTitle(guiGraphics);

        guiGraphics.drawString(this.font, MEMBERS, this.x(12), this.y(48), Ui.theme().muted(), false);
        guiGraphics.drawString(this.font, SPAWNS, this.x(12), this.y(121), Ui.theme().muted(), false);
        this.posBox.updateOutlineRendering(this.addButton.isHovered());
    }

    private void updatePositionValidation() {
        String posBoxValue = this.posBox.getValue();
        String[] args = posBoxValue.split(" ");
        //noinspection ConstantConditions
        this.posValid = args.length == 3
                && Arrays.stream(args).allMatch(s -> {
            try {
                Integer.parseInt(s);
            } catch (NumberFormatException e) {
                return false;
            }
            return true;
        })
                && Integer.parseInt(args[1]) >= Minecraft.getInstance().level.getMinBuildHeight()
                && Integer.parseInt(args[1]) < Minecraft.getInstance().level.getMaxBuildHeight()
                && !this.team.getPossibleSpawns().stream().map(TemplatesConfig.Spawn::pos).collect(Collectors.toSet()).contains(new BlockPos(Integer.parseInt(args[0]), Integer.parseInt(args[1]), Integer.parseInt(args[2])));

        if (this.posValid) this.posBox.setValid();
        else this.posBox.setInvalid();
        this.addButton.active = this.posValid && PermissionBridge.canManage(this.minecraft.player, this.team, PermissionBridge.Node.EDIT_SPAWNS);
    }

    @Nullable
    private BlockPos getPos() {
        if (this.posValid) {
            String value = this.posBox.getValue();
            String[] args = value.split(" ");
            int x = Integer.parseInt(args[0]);
            int y = Integer.parseInt(args[1]);
            int z = Integer.parseInt(args[2]);

            return new BlockPos(x, y, z);
        }

        return null;
    }
}
