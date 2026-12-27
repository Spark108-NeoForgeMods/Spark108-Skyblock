package ru.spark108.skyblock;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import ru.spark108.skyblock.config.common.WorldConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.util.WorldUtil;

import java.util.Optional;
import java.util.function.Predicate;

@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public final class VoidProtection {

    private static final int SEARCH_RADIUS = 3;

    private VoidProtection() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!WorldConfig.voidProtection || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        ServerLevel level = player.serverLevel();
        int bottom = level.getMinBuildHeight();
        if (player.getY() > bottom || !player.isAlive() || player.isSpectator()
                || player.getAbilities().flying || !WorldUtil.isSkyblock(level)) {
            return;
        }

        var team = ru.spark108.skyblock.protection.IslandAccess.team(level);
        var bounds = team == null ? null : ru.spark108.skyblock.protection.IslandAccess.bounds(team);
        boolean canBuild = team == null || ru.spark108.skyblock.protection.IslandAccess.permitted(team, player, "build");
        BlockPos origin = bounds == null ? BlockPos.containing(player.getX(), bottom, player.getZ())
                : BlockPos.containing(bounds.clampX(player.getX()), bottom, bounds.clampZ(player.getZ()));
        Optional<BlockPos> landing = findLanding(origin, pos -> (bounds == null || bounds.contains(pos)) && level.getWorldBorder().isWithinBounds(pos)
                && !ru.spark108.skyblock.compat.opac.OpacCompat.isServerClaim(level, pos)
                && (canBuild && level.isEmptyBlock(pos) || level.getBlockState(pos).is(Blocks.GLASS)), level::isEmptyBlock);

        if (player.isFallFlying()) {
            player.stopFallFlying();
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();

        if (landing.isPresent() && prepareGlass(level, landing.get())) {
            BlockPos floor = landing.get();
            player.teleportTo(level, floor.getX() + 0.5, bottom + 1, floor.getZ() + 0.5, player.getYRot(), player.getXRot());
        } else {
            // A completely obstructed bottom layer must not trap the player inside a build.
            WorldUtil.teleportToIsland(player, SkyblockSavedData.get(level).getSpawn());
        }
        // The connection restores its saved coordinates after ServerPlayer.doTick().
        player.connection.resetPosition();
    }

    private static boolean prepareGlass(ServerLevel level, BlockPos floor) {
        return level.getBlockState(floor).is(Blocks.GLASS) || level.setBlockAndUpdate(floor, Blocks.GLASS.defaultBlockState());
    }

    static Optional<BlockPos> findLanding(BlockPos origin, Predicate<BlockPos> canSupport, Predicate<BlockPos> isEmpty) {
        for (BlockPos pos : BlockPos.withinManhattan(origin, SEARCH_RADIUS, 0, SEARCH_RADIUS)) {
            if (canSupport.test(pos) && isEmpty.test(pos.above()) && isEmpty.test(pos.above(2))) {
                return Optional.of(pos.immutable());
            }
        }
        return Optional.empty();
    }
}
