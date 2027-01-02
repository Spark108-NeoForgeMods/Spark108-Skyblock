package ru.spark108.skyblock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

import static ru.spark108.skyblock.protection.SpawnProtection.active;
import static ru.spark108.skyblock.protection.SpawnProtection.bypass;

public final class SpawnProtectionEvents {
    private static boolean protectedEntity(Entity entity) {
        return entity != null && active(entity.level(), entity.blockPosition());
    }

    private static boolean automated(Entity actor) {
        return SpawnProtectionConfig.blockAutomation && (actor == null || actor instanceof FakePlayer
                || actor instanceof FallingBlockEntity);
    }

    private static boolean restrictedItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.getItem() instanceof BucketItem && SpawnProtectionConfig.blockFluids
                || stack.getItem() instanceof BlockItem && SpawnProtectionConfig.blockPlacement
                || SpawnProtectionConfig.blockFire && (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE))
                || SpawnProtectionConfig.blockBonemeal && stack.is(Items.BONE_MEAL)
                || SpawnProtection.denyItemUse(false, SpawnProtectionConfig.allowedItems.test(
                        BuiltInRegistries.ITEM.getKey(stack.getItem())));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void leftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (active(event.getLevel(), event.getPos()) && !bypass(event.getEntity())
                && (SpawnProtectionConfig.blockBreaking || automated(event.getEntity()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void blockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && active(level, event.getPos())
                && (SpawnProtectionConfig.blockBreaking || automated(event.getPlayer())) && !bypass(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void blockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity actor = event.getEntity();
        if (!SpawnProtectionConfig.blockPlacement && !automated(actor)) return;
        if (!active(level, event.getPos()) && !(event instanceof BlockEvent.EntityMultiPlaceEvent multi
                && multi.getReplacedBlockSnapshots().stream().anyMatch(snapshot -> active(level, snapshot.getPos())))) return;
        if (!(actor instanceof Player player) || !bypass(player)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void rightClick(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!active(level, pos)) return;
        Player player = event.getEntity();
        boolean bypass = bypass(player);
        boolean denyBlock = SpawnProtection.denyBlockUse(bypass, SpawnProtectionConfig.allowedBlocks.test(
                BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock())));
        boolean denyItem = !bypass && restrictedItem(event.getItemStack());
        // Vanilla also passes the held item directly to BlockState.useItemOn, even with useItem set to FALSE.
        if (automated(player) || denyItem || denyBlock && (player.isSpectator() || event.getItemStack().isEmpty())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }
        if (denyBlock) event.setUseBlock(TriState.FALSE);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void rightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (protectedEntity(event.getEntity()) && !bypass(event.getEntity())
                && (automated(event.getEntity()) || restrictedItem(event.getItemStack()))) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static boolean denyEntity(PlayerInteractEvent event, Entity target) {
        if (!protectedEntity(target) || bypass(event.getEntity())) return false;
        return automated(event.getEntity()) || restrictedItem(event.getItemStack())
                || SpawnProtectionConfig.blockEntityUse && !SpawnProtectionConfig.allowedEntities.test(
                        BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent.EntityInteract event) {
        if (denyEntity(event, event.getTarget())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void interactAt(PlayerInteractEvent.EntityInteractSpecific event) {
        if (denyEntity(event, event.getTarget())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void tool(BlockEvent.BlockToolModificationEvent event) {
        if (event.getLevel() instanceof Level level && active(level, event.getPos())
                && (SpawnProtectionConfig.blockPlacement || automated(event.getPlayer())) && !bypass(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void attack(AttackEntityEvent event) {
        if (protectedEntity(event.getTarget()) && !bypass(event.getEntity())
                && (SpawnProtectionConfig.blockDamage || automated(event.getEntity())
                || !(event.getTarget() instanceof Player) && SpawnProtectionConfig.blockEntityUse)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void projectile(ProjectileImpactEvent event) {
        if (!(event.getProjectile().level() instanceof ServerLevel level)) return;
        boolean denied = event.getRayTraceResult() instanceof EntityHitResult hit
                ? protectedEntity(hit.getEntity()) && (SpawnProtectionConfig.blockDamage
                    || !(hit.getEntity() instanceof Player) && SpawnProtectionConfig.blockEntityUse)
                : event.getRayTraceResult() instanceof BlockHitResult block && active(level, block.getBlockPos())
                    && (SpawnProtectionConfig.blockBreaking || SpawnProtectionConfig.blockBlockUse);
        if (denied && !(event.getProjectile().getOwner() instanceof Player player && bypass(player))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void damage(LivingIncomingDamageEvent event) {
        if (!SpawnProtectionConfig.blockDamage || !protectedEntity(event.getEntity())
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (event.getSource().getEntity() instanceof Player attacker && bypass(attacker)) return;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public void playerTick(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || !protectedEntity(player)) return;
        if (SpawnProtectionConfig.preventHunger) {
            player.getFoodData().setFoodLevel(20);
            player.getFoodData().setSaturation(20);
            player.getFoodData().setExhaustion(0);
        }
        if (SpawnProtectionConfig.restoreHealth && player.tickCount % 20 == 0) {
            player.setHealth(player.getMaxHealth());
            player.setAirSupply(player.getMaxAirSupply());
            player.clearFire();
        }
    }

    @SubscribeEvent
    public void piston(PistonEvent.Pre event) {
        if (SpawnProtectionConfig.blockPistons && event.getLevel() instanceof Level level
                && (active(level, event.getPos()) || active(level, event.getFaceOffsetPos()))) event.setCanceled(true);
    }

    @SubscribeEvent
    public void liquid(BlockEvent.FluidPlaceBlockEvent event) {
        if (!(event.getLevel() instanceof Level level) || !active(level, event.getPos())) return;
        if (event.getNewState().is(BlockTags.FIRE) ? SpawnProtectionConfig.blockFire : SpawnProtectionConfig.blockFluids) {
            event.setNewState(event.getOriginalState());
        }
    }

    @SubscribeEvent
    public void explosion(ExplosionEvent.Start event) {
        if (SpawnProtectionConfig.blockExplosions && active(event.getLevel(), BlockPos.containing(event.getExplosion().center()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void detonate(ExplosionEvent.Detonate event) {
        if (!SpawnProtectionConfig.blockExplosions || !(event.getLevel() instanceof ServerLevel level)
                || !SpawnProtection.hasProtectedArea(level)) return;
        event.getAffectedBlocks().removeIf(pos -> active(level, pos));
        event.getAffectedEntities().removeIf(SpawnProtectionEvents::protectedEntity);
    }

    @SubscribeEvent
    public void mobGrief(EntityMobGriefingEvent event) {
        if (SpawnProtectionConfig.blockMobGriefing && protectedEntity(event.getEntity())) event.setCanGrief(false);
    }

    @SubscribeEvent
    public void trample(BlockEvent.FarmlandTrampleEvent event) {
        if (SpawnProtectionConfig.blockMobGriefing && event.getLevel() instanceof Level level && active(level, event.getPos())
                && !(event.getEntity() instanceof Player player && bypass(player))) event.setCanceled(true);
    }

    @SubscribeEvent
    public void cropGrow(CropGrowEvent.Pre event) {
        if (SpawnProtectionConfig.blockCropGrowth && event.getLevel() instanceof Level level && active(level, event.getPos())) {
            event.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
        }
    }

    @SubscribeEvent
    public void bonemeal(BonemealEvent event) {
        if ((SpawnProtectionConfig.blockBonemeal || automated(event.getPlayer()))
                && active(event.getLevel(), event.getPos()) && !bypass(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void placementCheck(MobSpawnEvent.SpawnPlacementCheck event) {
        if (SpawnProtectionConfig.blockNaturalSpawns && SpawnProtection.naturalSpawn(event.getSpawnType())
                && active(event.getLevel().getLevel(), event.getPos())) {
            event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void spawnCheck(MobSpawnEvent.PositionCheck event) {
        if (SpawnProtectionConfig.blockNaturalSpawns && SpawnProtection.naturalSpawn(event.getSpawnType())
                && protectedEntity(event.getEntity())) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void finalizeSpawn(FinalizeSpawnEvent event) {
        if (SpawnProtectionConfig.blockNaturalSpawns && SpawnProtection.naturalSpawn(event.getSpawnType())
                && protectedEntity(event.getEntity())) {
            event.setSpawnCancelled(true);
        }
    }
}
