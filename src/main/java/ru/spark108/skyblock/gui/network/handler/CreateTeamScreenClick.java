package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.events.SkyblockHooks;
import ru.spark108.skyblock.template.ConfiguredTemplate;
import ru.spark108.skyblock.template.TemplateAccess;
import ru.spark108.skyblock.template.TemplateOffer;
import ru.spark108.skyblock.protection.TemplatePurchase;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.util.SkyComponents;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.network.SkyNetwork;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.LoadingResult;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.Optional;

public class CreateTeamScreenClick extends PacketHandler<CreateTeamScreenClick.Message> {

    public static final CustomPacketPayload.Type<CreateTeamScreenClick.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("create_team_screen_click"));

    public CreateTeamScreenClick() {
        super(TYPE, PacketFlow.SERVERBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        ServerPlayer player = (ServerPlayer) ctx.player();

        SkyNetwork network = SkyBlock.getNetwork();
        if (!PermissionBridge.has(player, PermissionBridge.Node.OPEN) || !PermissionBridge.has(player, PermissionBridge.Node.CREATE)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("missing_permissions"));
            return;
        }
        if (msg.name.isBlank() || msg.name.length() > Team.MAX_NAME_LENGTH) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_NAME_LENGTH.apply(msg.name));
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        ConfiguredTemplate template = TemplateLoader.getConfiguredTemplate(msg.shape);
        if (template == null) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("shape_does_not_exist").withStyle(ChatFormatting.RED));
            return;
        }
        if (!TemplateAccess.canUse(player, template.getName())) {
            String reason = TemplateAccess.allowedNames(player).isEmpty() ? "empty_templates" : "template_locked";
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text(reason));
            return;
        }

        SkyblockSavedData data = SkyblockSavedData.get(level);

        if (data.hasPlayerTeam(player)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_USER_HAS_TEAM);
            return;
        }
        if ("spawn".equalsIgnoreCase(msg.name) || data.teamExists(msg.name)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.ERROR_TEAM_ALREADY_EXIST.apply(msg.name));
            return;
        }

        if (msg.paletteIndex.isPresent()) {
            int index = msg.paletteIndex.get();
            if (!template.canSelectPalette() || index < 0 || index >= template.getTemplate().palettes.size()) {
                network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("shape_does_not_exist"));
                return;
            }
            template = template.onlyWithPalette(index);
        }

        TemplateOffer offer = TemplateLoader.serverOffer(template.getName());
        if (!offer.equals(msg.confirmed)) {
            network.syncTemplates(player);
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text("expansion.stale"));
            return;
        }
        if (SkyblockHooks.onCreateTeam(msg.name)) {
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, SkyComponents.DENIED_CREATE_TEAM);
            return;
        }

        ConfiguredTemplate selected = template;
        var result = TemplatePurchase.purchase(player, offer, () -> data.createTeam(msg.name, selected, player));
        Team team = result.value();
        if (team == null) {
            String reason = switch (result.status()) {
                case INSUFFICIENT -> "expansion.insufficient";
                case UNAVAILABLE -> "expansion.unavailable";
                case REFUND_FAILED -> "template_refund_failed";
                default -> "template_create_failed";
            };
            network.handleLoadingResult(ctx, LoadingResult.Status.FAIL, ComponentBuilder.text(reason));
            return;
        }

        team.setAllowVisit(msg.allowVisits);
        team.setAllowJoinRequest(msg.allowJoinRequests);
        if (!offer.free()) {
            data.saveAfterPurchase(player.server);
            SkyBlock.getLogger().info("Player {} purchased island {} from template {} for {} via {}",
                    player.getUUID(), team.getId(), selected.getName(), offer.formattedPrice(), offer.provider());
        }
        WorldUtil.teleportToIsland(player, team);
        network.handleLoadingResult(ctx, LoadingResult.Status.SUCCESS, SkyComponents.SUCCESS_CREATE_TEAM.apply(team.getName()).withStyle(ChatFormatting.GREEN));
    }

    public record Message(String name, String shape, Optional<Integer> paletteIndex, boolean allowVisits,
                          boolean allowJoinRequests, TemplateOffer confirmed) implements CustomPacketPayload {

        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                ((buffer, msg) -> {
                    buffer.writeUtf(msg.name);
                    buffer.writeUtf(msg.shape);
                    buffer.writeBoolean(msg.paletteIndex.isPresent());
                    msg.paletteIndex.ifPresent(buffer::writeVarInt);
                    buffer.writeBoolean(msg.allowVisits);
                    buffer.writeBoolean(msg.allowJoinRequests);
                    TemplateOffer.CODEC.encode(buffer, msg.confirmed);
                }), buffer -> new CreateTeamScreenClick.Message(
                        buffer.readUtf(),
                        buffer.readUtf(),
                        buffer.readBoolean() ? Optional.of(buffer.readVarInt()) : Optional.empty(),
                        buffer.readBoolean(),
                        buffer.readBoolean(),
                        TemplateOffer.CODEC.decode(buffer)
                ));

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return CreateTeamScreenClick.TYPE;
        }
    }
}
