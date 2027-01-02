package ru.spark108.skyblock.mixin;

import ru.spark108.skyblock.config.common.TemplatesConfig;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.template.ConfiguredTemplate;
import ru.spark108.skyblock.template.NetherPortalTemplate;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.util.TemplateUtil;
import ru.spark108.skyblock.util.WorldUtil;
import net.minecraft.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalBlockMixin {

    @Redirect(
            method = "getPortalDestination",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"
            )
    )
    private ServerLevel spark108_skyblock$getPortalDestinationLevel(MinecraftServer server, ResourceKey<Level> destination, ServerLevel currentLevel, Entity entity, BlockPos portalEntryPos) {
        return server.getLevel(WorldUtil.resolvePortalDestination(entity, currentLevel, destination));
    }

    @Inject(
            method = "getExitPortal",
            at = @At("HEAD"),
            cancellable = true
    )
    private void spark108_skyblock$getExitPortal(ServerLevel destination, Entity entity, BlockPos pos, BlockPos exitPos, boolean isToNether, WorldBorder worldBorder, CallbackInfoReturnable<DimensionTransition> cir) {
        if (!isToNether || TemplateLoader.getNetherPortalTemplate() == null) {
            return;
        }

        if (destination.getPortalForcer().findClosestPortalPosition(exitPos, isToNether, worldBorder).isPresent()) {
            return;
        }

        Direction.Axis portalAxis = entity.level().getBlockState(pos).getOptionalValue(NetherPortalBlock.AXIS).orElse(Direction.Axis.X);
        Direction dir = Direction.get(Direction.AxisDirection.POSITIVE, portalAxis);
        Rotation rotation = dir == Direction.SOUTH ? Rotation.CLOCKWISE_90 : Rotation.NONE;

        NetherPortalTemplate netherPortalTemplate = TemplateLoader.getNetherPortalTemplate();
        BlockPos.MutableBlockPos startPos = exitPos.offset(netherPortalTemplate.getPortalOffset().rotate(rotation)).mutable();

        BlockPos.MutableBlockPos topPos = startPos.immutable().above(netherPortalTemplate.getStructure().size.getY()).mutable();
        int logicalBuildHeight = destination.getMinBuildHeight() + destination.getLogicalHeight();
        if (logicalBuildHeight < topPos.getY()) {
            topPos.setY(logicalBuildHeight);
            int i = 1;
            while (destination.getBlockState(topPos).is(Blocks.BEDROCK)) {
                topPos.move(Direction.DOWN);
                i++;
            }
            startPos.setY(logicalBuildHeight - netherPortalTemplate.getStructure().size.getY() - i);
        }

        if (destination.getMinBuildHeight() > startPos.getY()) {
            startPos.setY(destination.getMinBuildHeight());
            while (destination.getBlockState(startPos).is(Blocks.BEDROCK)) {
                startPos.move(Direction.UP);
            }
        }
        var settings = TemplateUtil.STRUCTURE_PLACE_SETTINGS.copy().setRotation(rotation);
        var area = netherPortalTemplate.getStructure().getBoundingBox(settings, startPos);
        // Let vanilla find a different exit if the template would straddle the border.
        if (!worldBorder.isWithinBounds(new BlockPos(area.minX(), area.minY(), area.minZ()))
                || !worldBorder.isWithinBounds(new BlockPos(area.maxX(), area.maxY(), area.maxZ()))) return;
        netherPortalTemplate.getStructure().placeInWorld(destination,
                startPos, startPos,
                settings,
                destination.random,
                Block.UPDATE_ALL);

        BlockPos portalBlockPos = startPos.offset(netherPortalTemplate.getPortalOffset().multiply(-1).rotate(rotation));

        if (!TemplatesConfig.netherSpreads.spreads().isEmpty()) {
            SkyblockSavedData data = SkyblockSavedData.get(destination.getServer().overworld());
            Team team = data.getTeamFromPlayer(entity.getUUID());
            if (team == null) {
                Team spawn = data.getSpawn();
                if (spawn.getPlayers().contains(entity.getUUID())) {
                    team = spawn;
                }
            }

            ConfiguredTemplate.placeNetherSpreads(TemplatesConfig.netherSpreads, destination, team, portalBlockPos, destination.random, Block.UPDATE_ALL);
        }

        BlockUtil.FoundRectangle rectangle = new BlockUtil.FoundRectangle(portalBlockPos, 2, 3);
        cir.setReturnValue(NetherPortalBlock.getDimensionTransitionFromExit(entity, pos, rectangle, destination, DimensionTransition.PLAY_PORTAL_SOUND));
    }
}
