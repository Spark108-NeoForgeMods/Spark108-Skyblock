package ru.spark108.skyblock.compat;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.teamresourceful.resourcefullib.common.color.Color;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.config.common.CadmusConfig;
import ru.spark108.skyblock.config.common.SpawnConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.util.SkyComponents;
import earth.terrarium.cadmus.api.claims.ClaimApi;
import earth.terrarium.cadmus.api.flags.FlagApi;
import earth.terrarium.cadmus.api.flags.types.ColorFlag;
import earth.terrarium.cadmus.api.flags.types.StringFlag;
import earth.terrarium.cadmus.api.teams.TeamId;
import earth.terrarium.cadmus.common.flags.Flags;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.Optional;
import java.util.UUID;

public class CadmusCompat {

    public static final String MODID = "cadmus";
    public static final ResourceLocation ID = SkyBlock.getInstance().resource(MODID);

    public static LiteralArgumentBuilder<CommandSourceStack> spawnProtectionCommand() {
        return Commands.literal(MODID)
                .requires(PermissionManager.INSTANCE::mayExecuteOpCommand)
                .then(Commands.literal(SkyBlock.getInstance().modid)
                        .then(Commands.literal("protectSpawn")
                                .executes(source -> {
                                    ServerLevel level = source.getSource().getLevel();
                                    SkyblockSavedData data = SkyblockSavedData.get(level);
                                    CadmusCompat.protectSpawn(level, data.getSpawn(), true);
                                    source.getSource().sendSuccess(() -> SkyComponents.CADMUS_CLAIM_SPAWN, true);
                                    return 1;
                                })));
    }

    public static void protectSpawn(ServerLevel level, Team spawnTeam) {
        CadmusCompat.protectSpawn(level, spawnTeam, false);
    }

    public static void protectSpawn(ServerLevel level, Team spawnTeam, boolean forced) {
        if (!CadmusConfig.protectSpawnChunks && !forced) {
            return;
        }

        UUID adminTeam = FlagApi.API.createAdminTeam(level.getServer(), spawnTeam.getName());
        TeamId teamId = TeamId.ofAdmin(adminTeam);
        FlagApi.API.setFlag(level.getServer(), adminTeam, Flags.DISPLAY_NAME.id(), new StringFlag(Flags.DISPLAY_NAME.id(), CadmusConfig.displayName.getString()));
        FlagApi.API.setFlag(level.getServer(), adminTeam, Flags.COLOR.id(), new ColorFlag(Flags.COLOR.id(), new Color(Optional.ofNullable(CadmusConfig.displayName.getStyle().getColor()).orElse(TextColor.fromRgb(0xffffff)).getValue())));

        ChunkPos pos = level.getChunk(spawnTeam.getIsland().getCenter()).getPos();
        for (int xOffset = -SpawnConfig.spawnProtectionRadius; xOffset <= SpawnConfig.spawnProtectionRadius; xOffset++) {
            for (int zOffset = -SpawnConfig.spawnProtectionRadius; zOffset <= SpawnConfig.spawnProtectionRadius; zOffset++) {
                ClaimApi.API.claim(level, teamId, new ChunkPos(pos.x + xOffset, pos.z + zOffset), false);
            }
        }
    }
}
