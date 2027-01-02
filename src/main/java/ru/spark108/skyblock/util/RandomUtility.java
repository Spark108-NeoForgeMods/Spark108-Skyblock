package ru.spark108.skyblock.util;

import com.google.common.collect.Lists;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.yggdrasil.ProfileResult;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.compat.CuriosCompat;
import ru.spark108.skyblock.config.StartingInventory;
import ru.spark108.skyblock.config.common.CustomizationConfig;
import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.registration.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.FileUtil;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.UsernameCache;

import javax.annotation.Nonnull;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Predicate;

public class RandomUtility {

    public static void dropInventories(Player player) {
        if (player.isSpectator() || player.isCreative()) {
            return;
        }

        player.getInventory().dropAll();
        if (ModList.get().isLoaded(CuriosCompat.MODID)) {
            CuriosCompat.dropInventory(player);
        }
    }

    public static void setStartInventory(ServerPlayer player) {
        if (player.isSpectator() || player.isCreative()) {
            return;
        }

        // vanilla inventory
        StartingInventory.getStarterItems().forEach(entry -> {
            if (entry.getLeft() == EquipmentSlot.MAINHAND) {
                player.getInventory().add(entry.getRight().copy());
            } else {
                player.setItemSlot(entry.getLeft(), entry.getRight().copy());
            }
        });

        if (ModList.get().isLoaded(CuriosCompat.MODID)) {
            CuriosCompat.setStartInventory(player);
        }
    }

    public static Component getFormattedPos(BlockPos pos) {
        return ComponentUtils.wrapInSquareBrackets(Component.translatable("chat.coordinates", pos.getX(), pos.getY(), pos.getZ()).withStyle(style -> style
                .withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + pos.getX() + " " + pos.getY() + " " + pos.getZ()))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.coordinates.tooltip")))));
    }

    public static String formattedCooldown(long ticks) {
        int realTime = (int) Math.ceilDiv(Math.max(0L, ticks), 20L);
        int min = realTime / 60;
        String sec = String.format("%02d", realTime % 60);

        return String.format("%s:%s", min, sec);
    }

    public static void deleteTeamIfEmpty(SkyblockSavedData data, Team team) {
        if (team.isEmpty() && CustomizationConfig.deleteTeamsAutomatically) {
            data.deleteTeam(team.getId());
            SkyBlock.getLogger().info("Team {} ({}) was deleted. No player left.", team.getName(), team.getId());
        }
    }

    public static Set<GameProfile> getGameProfiles(ServerLevel level) {
        MinecraftServer server = level.getServer();
        net.minecraft.server.players.GameProfileCache profileCache = server.getProfileCache();

        Set<GameProfile> profiles = new HashSet<>();
        Set<UUID> cachedIds = new HashSet<>();

        //noinspection DataFlowIssue
        profileCache.load().forEach(info -> {
            GameProfile gp = info.getProfile();
            if (gp.getId().equals(Util.NIL_UUID)) {
                return;
            }

            profiles.add(gp);
            cachedIds.add(gp.getId());
        });

        final int cachedProfilesAmount = cachedIds.size();
        Set<UUID> usedCachedIds = new HashSet<>();
        int uncachedProfilesAmount = 0;
        int totalProfilesAmount = 0;

        // check if all the members were in the cache and add these tags if needed
        for (Team team : SkyblockSavedData.get(level).getTeams()) {
            for (UUID id : team.getPlayers()) {
                if (id.equals(Util.NIL_UUID)) continue;

                totalProfilesAmount++;

                if (cachedIds.contains(id)) {
                    usedCachedIds.add(id);
                    continue;
                }

                String lastKnownUsername = UsernameCache.getLastKnownUsername(id);
                if (lastKnownUsername != null) {
                    profiles.add(new GameProfile(id, lastKnownUsername));
                    uncachedProfilesAmount++;
                    continue;
                }

                Optional<GameProfile> cachedNow = profileCache.get(id);
                if (cachedNow.isPresent()) {
                    profiles.add(cachedNow.get());
                    uncachedProfilesAmount++;
                    continue;
                }

                uncachedProfilesAmount++;

                boolean enforceProfileSecurity = CustomizationConfig.forceUnsecureProfileNames || server.enforceSecureProfile();

                GameProfile fetched = fetchProfileOrUnknown(server, id, enforceProfileSecurity);
                profileCache.add(fetched);
                profiles.add(fetched);
            }
        }

        int usedCachedProfilesAmount = usedCachedIds.size();
        int unusedCachedProfilesAmount = cachedProfilesAmount - usedCachedProfilesAmount;

        SkyBlock.getLogger().info(
                "Cached profiles: {} ({} unused), uncached profiles: {}, total profiles: {}",
                cachedProfilesAmount, unusedCachedProfilesAmount,
                uncachedProfilesAmount, totalProfilesAmount
        );

        return profiles;
    }

    private static GameProfile fetchProfileOrUnknown(MinecraftServer server,
            UUID id,
            boolean enforceSecure) {
        GameProfile unnamed = new GameProfile(id, "Unknown");
        try {
            ProfileResult result = server.getSessionService().fetchProfile(id, enforceSecure);
            return result != null ? result.profile() : unnamed;
        } catch (IllegalArgumentException ex) {
            SkyBlock.getLogger().error(
                    "Problems filling profile properties for id {} with requiring secure {}",
                    id, enforceSecure);
            return unnamed;
        }
    }

    /**
     * @return Set of set spawn points
     */
    // [Vanilla copy]
    public static Set<TemplatesConfig.Spawn> fillTemplateFromWorld(StructureTemplate template, Level level, BlockPos pos, Vec3i box, boolean withEntities, Collection<Block> toIgnore) {
        Set<TemplatesConfig.Spawn> spawns = new HashSet<>();
        if (box.getX() >= 1 && box.getY() >= 1 && box.getZ() >= 1) {
            BlockPos blockpos = pos.offset(box).offset(-1, -1, -1);
            List<StructureTemplate.StructureBlockInfo> specialBlocks = Lists.newArrayList();
            List<StructureTemplate.StructureBlockInfo> blocksWithTag = Lists.newArrayList();
            List<StructureTemplate.StructureBlockInfo> normalBlocks = Lists.newArrayList();
            BlockPos minPos = new BlockPos(Math.min(pos.getX(), blockpos.getX()), Math.min(pos.getY(), blockpos.getY()), Math.min(pos.getZ(), blockpos.getZ()));
            BlockPos maxPos = new BlockPos(Math.max(pos.getX(), blockpos.getX()), Math.max(pos.getY(), blockpos.getY()), Math.max(pos.getZ(), blockpos.getZ()));
            template.size = box;

            for (BlockPos actPos : BlockPos.betweenClosed(minPos, maxPos)) {
                BlockPos relPos = actPos.subtract(minPos);
                BlockState state = level.getBlockState(actPos);
                if (toIgnore.isEmpty() || !toIgnore.contains(state.getBlock())) {
                    if (state.is(ModBlocks.spawnBlock)) {
                        WorldUtil.SpawnDirection direction = WorldUtil.SpawnDirection.fromDirection(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
                        spawns.add(new TemplatesConfig.Spawn(relPos, direction));
                        // prevent spawn block being replaced by solid block in a cave
                        if (toIgnore.contains(Blocks.AIR)) {
                            continue;
                        }

                        state = Blocks.AIR.defaultBlockState();
                    }
                    BlockEntity blockEntity = level.getBlockEntity(actPos);
                    StructureTemplate.StructureBlockInfo blockInfo;
                    if (blockEntity != null) {
                        blockInfo = new StructureTemplate.StructureBlockInfo(relPos, state, blockEntity.saveWithId(level.registryAccess()));
                    } else {
                        blockInfo = new StructureTemplate.StructureBlockInfo(relPos, state, null);
                    }

                    StructureTemplate.addToLists(blockInfo, specialBlocks, blocksWithTag, normalBlocks);
                }
            }

            List<StructureTemplate.StructureBlockInfo> sortedBlocks = StructureTemplate.buildInfoList(specialBlocks, blocksWithTag, normalBlocks);
            template.palettes.clear();
            template.palettes.add(new StructureTemplate.Palette(sortedBlocks));
            if (withEntities) {
                template.fillEntityList(level, minPos, maxPos.offset(1, 1, 1));
            } else {
                template.entityInfoList.clear();
            }
        }

        return spawns;
    }

    public static String normalize(String s) {
        return FileUtil.sanitizeName(s.toLowerCase(Locale.ROOT));
    }

    public static Path getFilePath(Path parentFolder, String name, String extension) {
        return getFilePath(parentFolder, name, extension, unused -> false);
    }

    public static Path getFilePath(Path parentFolder, String name, String extension, Predicate<String> reserved) {
        String base = name == null || name.isBlank() ? "template" : normalize(name);
        for (int index = 0; ; index++) {
            String id = index == 0 ? base : base + "_" + index;
            Path file = parentFolder.resolve(id + "." + extension);
            if (!Files.exists(file) && !reserved.test(id)) return file;
        }
    }

    public static String shorten(@Nonnull Font font, String name, int length) {
        String s = name;
        int k = 0;
        while (font.width(s) > length) {
            s = name.substring(0, name.length() - k).trim() + "...";
            k++;
        }

        return s;
    }
}
