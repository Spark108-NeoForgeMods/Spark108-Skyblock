package ru.spark108.skyblock.protection;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.*;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.compat.opac.OpacCompat;
import ru.spark108.skyblock.config.common.ProtectionConfig;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.limits.IslandCounts;

@EventBusSubscriber(modid = SkyBlock.MOD_ID)
public final class ProtectionEvents {
    private ProtectionEvents() {}

    private static boolean denied(Team team, Player player, String action) {
        return !IslandAccess.permitted(team, player, action);
    }

    private static boolean restricted(ServerLevel level, Team team, Player player, BlockPos pos, boolean breaking) {
        if (player instanceof FakePlayer && OpacCompat.isServerClaim(level, pos)) return true;
        if (denied(team, player, "build")) return true;
        return !(breaking ? IslandAccess.travel(team) : IslandAccess.bounds(team)).contains(pos);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team != null && restricted(level, team, event.getPlayer(), event.getPos(), true)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team == null) return;
        if (!IslandAccess.bounds(team).contains(event.getPos())
                || event.getEntity() instanceof Player p && restricted(level, team, p, event.getPos(), false)
                || event.getEntity() instanceof FallingBlockEntity && OpacCompat.isServerClaim(level, event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team != null && restricted(level, team, event.getEntity(), event.getPos(), true)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team == null) return;
        Player player = event.getEntity();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        boolean inBounds = IslandAccess.bounds(team).contains(pos);
        boolean container = state.getMenuProvider(level, pos) != null || level.getBlockEntity(pos) instanceof net.minecraft.world.Container;
        boolean dismantling = !inBounds && container && IslandAccess.travel(team).contains(pos) && team.hasPlayer(player);
        if (!inBounds && !dismantling) {
            event.setCanceled(true);
            return;
        }

        String action;
        if (state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS) || state.is(BlockTags.FENCE_GATES)) action = "doors";
        else if (state.is(BlockTags.BUTTONS) || state.is(Blocks.LEVER)) action = "controls";
        else if (container) action = "containers";
        else if (state.hasBlockEntity() || state.getBlock() instanceof BaseEntityBlock) action = "machines";
        else action = "build";

        boolean denyBlock = denied(team, player, action);
        boolean bucket = event.getItemStack().getItem() instanceof BucketItem;
        boolean denyItem = !inBounds || denied(team, player, bucket ? "buckets" : "build");
        if (event.getItemStack().getItem() instanceof BlockItem item && !denyItem) {
            BlockPos placed = state.canBeReplaced() || event.getFace() == null ? pos : pos.relative(event.getFace());
            if (!IslandAccess.bounds(team).contains(placed) || !IslandCounts.allows(level, team, placed, item.getBlock())) {
                denyItem = true;
                player.displayClientMessage(Component.literal("Проверьте границы и лимиты острова: /skyblock limits"), true);
            }
        }
        if (denyBlock) event.setUseBlock(TriState.FALSE);
        if (denyItem) event.setUseItem(TriState.FALSE);
        if (denyBlock && (denyItem || event.getItemStack().isEmpty())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team == null) return;
        boolean bucket = event.getItemStack().getItem() instanceof BucketItem;
        if ((bucket || event.getItemStack().getItem() instanceof BlockItem)
                && denied(team, event.getEntity(), bucket ? "buckets" : "build")) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTool(BlockEvent.BlockToolModificationEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getPlayer() == null) return;
        Team team = IslandAccess.team(level);
        if (team != null && restricted(level, team, event.getPlayer(), event.getPos(), false)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBonemeal(BonemealEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team != null && event.getPlayer() != null && restricted(level, team, event.getPlayer(), event.getPos(), false)) event.setCanceled(true);
    }

    private static boolean preventEntityUse(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        Team team = IslandAccess.team(level);
        return team != null && denied(team, player, "entities");
    }

    @SubscribeEvent
    public static void onEntityUse(PlayerInteractEvent.EntityInteract event) {
        if (preventEntityUse(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onSpecificUse(PlayerInteractEvent.EntityInteractSpecific event) {
        if (preventEntityUse(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || !ProtectionConfig.enabled) return;
        Team team = IslandAccess.team(level);
        if (team == null || IslandAccess.bypass(event.getEntity())) return;
        if (event.getTarget() instanceof Player ? !team.policy().enabled("pvp") : preventEntityUse(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onProjectile(ProjectileImpactEvent event) {
        if (!(event.getProjectile().level() instanceof ServerLevel level)
                || !(event.getProjectile().getOwner() instanceof Player player)) return;
        Team team = IslandAccess.team(level);
        if (team == null) return;
        if (event.getRayTraceResult() instanceof EntityHitResult hit) {
            if (hit.getEntity() == player || !ProtectionConfig.enabled || IslandAccess.bypass(player)) return;
            if (hit.getEntity() instanceof Player ? !team.policy().enabled("pvp") : denied(team, player, "entities")) {
                event.setCanceled(true);
            }
        } else if (event.getRayTraceResult() instanceof BlockHitResult hit && event.getProjectile() instanceof AbstractArrow
                && restricted(level, team, player, hit.getBlockPos(), false)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || !ProtectionConfig.enabled
                || !(event.getSource().getEntity() instanceof Player attacker) || attacker == event.getEntity()) return;
        Team team = IslandAccess.team(level);
        if (team == null || IslandAccess.bypass(attacker)) return;
        if (event.getEntity() instanceof Player ? !team.policy().enabled("pvp") : denied(team, attacker, "entities")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (!(event.getPlayer().level() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team != null && denied(team, event.getPlayer(), "pickup")) event.setCanPickup(TriState.FALSE);
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        Team team = IslandAccess.team(player.serverLevel());
        if (team != null && denied(team, player, "drop")) {
            // Toss fires after removing the stack. Only cancel when it can be returned.
            var stack = event.getEntity().getItem();
            if (player.getInventory().add(stack) && stack.isEmpty()) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMobGrief(EntityMobGriefingEvent event) {
        if (event.getEntity() == null || !(event.getEntity().level() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team != null && ProtectionConfig.enabled && !team.policy().enabled("mob_griefing")) event.setCanGrief(false);
    }

    @SubscribeEvent
    public static void onTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team != null && ProtectionConfig.enabled && (event.getEntity() instanceof Player p
                ? restricted(level, team, p, event.getPos(), false) : !team.policy().enabled("mob_griefing"))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onSpawn(MobSpawnEvent.PositionCheck event) {
        ServerLevel level = event.getLevel().getLevel();
        if (!ProtectionConfig.enabled || !level.getServer().isSameThread()) return;
        Team team = IslandAccess.team(level);
        if (team == null) return;
        MobCategory category = event.getEntity().getType().getCategory();
        if (!team.policy().enabled(category == MobCategory.MONSTER ? "hostile_spawns" : "peaceful_spawns")) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team == null) return;
        if (ProtectionConfig.enabled && !team.policy().enabled("explosions")) {
            event.getAffectedBlocks().clear();
        } else {
            var bounds = IslandAccess.bounds(team);
            event.getAffectedBlocks().removeIf(pos -> !bounds.contains(pos) || OpacCompat.isServerClaim(level, pos));
        }
    }

    @SubscribeEvent
    public static void onPiston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Team team = IslandAccess.team(level);
        if (team == null) return;
        var bounds = IslandAccess.bounds(team);
        if (!bounds.contains(event.getPos()) || !bounds.contains(event.getFaceOffsetPos())
                || OpacCompat.isServerClaim(level, event.getFaceOffsetPos())) event.setCanceled(true);
    }

    public static boolean allowedMove(ServerLevel level, net.minecraft.world.level.block.piston.PistonStructureResolver helper) {
        Team team = IslandAccess.team(level);
        if (team == null) return true;
        var bounds = IslandAccess.bounds(team);
        var direction = helper.getPushDirection();
        for (BlockPos pos : helper.getToPush()) {
            BlockPos dest = pos.relative(direction);
            if (!bounds.contains(pos) || !bounds.contains(dest) || OpacCompat.isServerClaim(level, pos)
                    || OpacCompat.isServerClaim(level, dest)) {
                return false;
            }
        }
        for (BlockPos pos : helper.getToDestroy()) {
            if (!bounds.contains(pos) || OpacCompat.isServerClaim(level, pos)) {
                return false;
            }
        }
        return IslandCounts.canMove(level, helper.getToPush(), direction);
    }
}
