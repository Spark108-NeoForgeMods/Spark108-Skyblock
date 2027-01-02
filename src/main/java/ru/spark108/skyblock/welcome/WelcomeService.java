package ru.spark108.skyblock.welcome;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.api.SkyBlockAPI;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.gui.network.handler.OpenWelcome;
import ru.spark108.skyblock.gui.network.handler.WelcomeAction;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.protection.WelcomePayout;
import ru.spark108.skyblock.util.WorldUtil;
import ru.spark108.skyblock.welcome.WelcomeRewards.Preview;
import ru.spark108.skyblock.welcome.WelcomeRewards.Result;
import ru.spark108.skyblock.welcome.WelcomeRewards.Status;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** All mutations happen on the server thread. Opening a window never reserves another place or grants rewards. */
public final class WelcomeService {
    static final String RECEIPT = SkyBlock.MOD_ID + ":welcome_delivery";
    private static final Map<UUID, Boolean> OPEN = new HashMap<>();
    private static final Set<UUID> REMIND = new HashSet<>();

    private WelcomeService() {}

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("welcome").executes(context -> {
            WorldUtil.checkSkyblock(context.getSource());
            ServerPlayer player = context.getSource().getPlayerOrException();
            SkyBlock.getNetwork().syncPermissions(player);
            SkyBlock.getNetwork().updateData(player, null);
            send(player, false, Result.NONE);
            return 1;
        });
    }

    public static void join(ServerPlayer player, SkyblockSavedData data, boolean alreadyJoined) {
        if (player instanceof FakePlayer || !SkyBlockAPI.teamManagementEnabled() || !WorldUtil.isSkyblock(player.level())) return;
        UUID id = player.getUUID();
        try {
            var book = WelcomeConfig.read();
            book.reserve(id, player.getGameProfile().getName());
            var status = book.preview(id).status();
            if (status == Status.RESERVED || status == Status.PENDING) REMIND.add(id);
        } catch (IOException | RuntimeException error) {
            SkyBlock.getLogger().error("Failed to reserve welcome reward for {}", id, error);
        }
        if (data.getOrCreateMetaInfo(player).needsWelcome(alreadyJoined)) send(player, false, Result.NONE);
    }

    public static void forget(ServerPlayer player) {
        OPEN.remove(player.getUUID());
        REMIND.remove(player.getUUID());
    }

    public static void refresh(ServerPlayer player) {
        UUID id = player.getUUID();
        Boolean wasMember = OPEN.get(id);
        if (wasMember == null && !REMIND.contains(id)) return;
        boolean member = hasIsland(player);
        if (wasMember != null) {
            if (member != wasMember) send(player, true, Result.NONE);
        } else if (member && REMIND.remove(id)) {
            player.sendSystemMessage(ComponentBuilder.text("welcome.reward.reminder")
                    .withStyle(style -> style.withColor(ChatFormatting.GOLD).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/skyblock welcome"))));
        }
    }

    private static boolean hasIsland(ServerPlayer player) {
        return hasIsland(SkyblockSavedData.get(player.level()), player.getUUID());
    }

    static boolean hasIsland(SkyblockSavedData data, UUID id) {
        var team = data.getTeamFromPlayer(id);
        return team != null && !team.isSpawn() && team.hasPlayer(id);
    }

    public static void handle(ServerPlayer player, WelcomeAction.Message action) {
        UUID id = player.getUUID();
        if (!OPEN.containsKey(id) || player instanceof FakePlayer) return;
        if (action == WelcomeAction.Message.ACKNOWLEDGE) {
            OPEN.remove(id);
            SkyblockSavedData.get(player.level()).getOrCreateMetaInfo(player).acceptWelcome();
            return;
        }
        Result result;
        try {
            boolean eligible = SkyBlockAPI.teamManagementEnabled() && WorldUtil.isSkyblock(player.level()) && hasIsland(player);
            result = WelcomeConfig.read().claim(id, eligible, slot -> WelcomePayout.check(player, slot), slot -> {
                var outcome = WelcomePayout.deliver(player, slot);
                if (outcome == WelcomePayout.Status.DELIVERED && !slot.isCurrency()) {
                    if (!saveInventory(player)) return WelcomePayout.Status.UNCERTAIN;
                }
                return outcome;
            });
            if (result == Result.SUCCESS) {
                REMIND.remove(id);
                SkyBlock.getLogger().info("Delivered first-player welcome rewards to {}", id);
            }
        } catch (IOException | RuntimeException error) {
            SkyBlock.getLogger().error("Welcome reward persistence failed for {}. Check the first-player ledger.", id, error);
            result = Result.STORAGE;
        }
        send(player, true, result);
    }

    private static boolean saveInventory(ServerPlayer player) {
        // Vanilla can log a save failure and return normally. Confirm this exact save before advancing the ledger.
        UUID receipt = UUID.randomUUID();
        var data = player.getPersistentData();
        data.putUUID(RECEIPT, receipt);
        try {
            player.server.getPlayerList().save(player);
            Path file = player.server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getStringUUID() + ".dat");
            if (savedReceipt(file, receipt)) return true;
            SkyBlock.getLogger().error("Missing inventory save receipt for welcome reward of {}", player.getUUID());
        } catch (IOException | RuntimeException error) {
            SkyBlock.getLogger().error("Cannot confirm inventory save for welcome reward of {}", player.getUUID(), error);
        } finally {
            data.remove(RECEIPT);
        }
        return false;
    }

    static boolean savedReceipt(Path file, UUID receipt) throws IOException {
        var saved = NbtIo.readCompressed(file, NbtAccounter.create(64L * 1024 * 1024)).getCompound("NeoForgeData");
        return saved.hasUUID(RECEIPT) && receipt.equals(saved.getUUID(RECEIPT));
    }

    private static void send(ServerPlayer player, boolean update, Result result) {
        boolean member = hasIsland(player);
        OPEN.put(player.getUUID(), member);
        Preview preview;
        try {
            preview = WelcomeConfig.read().preview(player.getUUID());
        } catch (RuntimeException error) {
            SkyBlock.getLogger().error("Invalid first-player reward settings. No reward will be issued.", error);
            preview = Preview.DISABLED;
        }
        PacketDistributor.sendToPlayer(player, new OpenWelcome.Message(WelcomeConfig.lines(), member, preview, result, update));
    }
}
