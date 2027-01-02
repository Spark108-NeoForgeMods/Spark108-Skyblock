package ru.spark108.skyblock.protection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import ru.spark108.skyblock.config.common.BorderConfig;
import ru.spark108.skyblock.protection.ExpansionEconomy.Payment;
import ru.spark108.skyblock.protection.IslandExpansion.Status;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

@Isolated
class IslandRadiusLimitTest {
    private final int originalMax = BorderConfig.maxRadius;
    private final int originalDefault = BorderConfig.defaultRadius;
    private final UUID owner = UUID.randomUUID();
    private final long now = System.currentTimeMillis();

    @AfterEach
    void restoreConfig() {
        BorderConfig.maxRadius = originalMax;
        BorderConfig.defaultRadius = originalDefault;
    }

    @Test
    void configuredMaximumAppliesToDefaultRankAndAdminValues() {
        assertEquals(1000, BorderConfig.maxRadius);
        BorderConfig.defaultRadius = 1500;
        var policy = new IslandPolicy();
        assertEquals(1000, policy.radius());
        assertFalse(policy.canPurchase(1));
        policy.updatePermission(500, now);
        assertEquals(500, policy.radius());
        policy.updatePermission(IslandBounds.MAX_RADIUS, now);
        assertEquals(1000, policy.radius());
        policy.overrideRadius(1200);
        assertEquals(1000, policy.radius());
        BorderConfig.maxRadius = 1400;
        policy.recalculate(now);
        assertEquals(1200, policy.radius());
        policy.overrideRadius(0);
        assertEquals(1400, policy.radius());
        assertFalse(policy.canPurchase(1));
    }

    @Test
    void smallestMaximumStillProducesAFiniteTwoByTwoIsland() {
        BorderConfig.maxRadius = 1;
        var policy = new IslandPolicy();
        policy.updatePermission(-1, now);
        assertEquals(1, policy.radius());
        var bounds = new IslandBounds(0, 0, policy.radius());
        assertTrue(bounds.contains(-1, -1));
        assertTrue(bounds.contains(0, 0));
        assertFalse(bounds.contains(-2, 0));
        assertFalse(bounds.contains(0, 1));
        assertFalse(policy.canPurchase(1));
    }

    @Test
    void legacyMaximumMarkersFollowConfigChangesAfterSaving() {
        for (String source : new String[]{"permission", "admin"}) {
            BorderConfig.maxRadius = 1000;
            var old = new IslandPolicy().save(null);
            old.putUUID("owner", owner);
            old.putInt(source, -1);
            old.putInt("radius", -1);
            var policy = new IslandPolicy();
            policy.load(old, Set.of(owner));
            assertEquals(1000, policy.radius(), source);
            assertEquals(1000, policy.travelRadius(now), source);
            assertFalse(policy.canPurchase(1), source);
            var disk = policy.save(null);
            assertEquals(-1, disk.getInt(source), source);
            assertEquals(1000, disk.getInt("radius"), source);
            BorderConfig.maxRadius = 1500;
            var restored = new IslandPolicy();
            restored.load(disk, Set.of(owner));
            assertEquals(1500, restored.radius(), source);
        }
    }

    @Test
    void reducedCeilingPreservesBothBonusesWithoutGrantingTravelBeyondIt() {
        var policy = new IslandPolicy(id -> 70);
        policy.reconcileMembers(Set.of(owner));
        policy.updatePermission(800, now);
        policy.purchase(120);
        assertEquals(990, policy.radius());

        BorderConfig.maxRadius = 150;
        policy.recalculate(now);
        assertEquals(150, policy.radius());
        assertEquals(150, policy.travelRadius(now));
        assertEquals(0, policy.graceUntil());
        assertFalse(policy.canPurchase(1));
        var restored = new IslandPolicy(id -> 70);
        restored.load(policy.save(null), Set.of(owner));
        assertEquals(800, restored.permissionRadius());
        assertEquals(120, restored.purchasedRadius());
        assertEquals(70, restored.questRadius());
        assertEquals(150, restored.radius());
        BorderConfig.maxRadius = 1000;
        restored.recalculate(now);
        assertEquals(990, restored.radius());
        assertTrue(restored.canPurchase(10));
        assertFalse(restored.canPurchase(11));
    }

    @Test
    void existingDowngradeGraceIsClippedWithoutExtendingItsDeadline() {
        var policy = new IslandPolicy();
        policy.updatePermission(900, now);
        policy.updatePermission(300, now);
        long deadline = policy.graceUntil();
        assertTrue(deadline > now);
        BorderConfig.maxRadius = 400;
        policy.recalculate(now + 1);
        assertEquals(300, policy.radius());
        assertEquals(deadline, policy.graceUntil());
        assertEquals(400, policy.travelRadius(deadline - 1));
        assertEquals(300, policy.travelRadius(deadline));

        BorderConfig.maxRadius = 300;
        policy.recalculate(now + 2);
        assertEquals(0, policy.graceUntil());
        assertEquals(300, policy.travelRadius(now + 2));
    }

    @Test
    void legacyTravelGrantsFromDiskCannotExceedTheNewMaximum() {
        long deadline = now + TimeUnit.DAYS.toMillis(1);
        for (int previous : new int[]{-1, 2000}) {
            var old = new IslandPolicy().save(null);
            old.putInt("previous", previous);
            old.putLong("grace_until", deadline);
            var policy = new IslandPolicy();
            policy.load(old, Set.of());
            assertEquals(128, policy.radius());
            assertEquals(1000, policy.travelRadius(deadline - 1));
            assertEquals(128, policy.travelRadius(deadline));
        }
    }

    @Test
    void oldAbsolutePurchasesAreConvertedUsingTheUncappedDefaultRadius() {
        BorderConfig.maxRadius = 100;
        var old = new IslandPolicy().save(null);
        old.remove("bonus");
        old.putInt("purchased", 450);
        old.putInt("radius", 450);
        var policy = new IslandPolicy();
        policy.load(old, Set.of());
        assertEquals(100, policy.radius());
        assertEquals(322, policy.purchasedRadius());
        BorderConfig.maxRadius = 600;
        var restored = new IslandPolicy();
        restored.load(policy.save(null), Set.of());
        assertEquals(450, restored.radius());
        assertEquals(322, restored.purchasedRadius());
    }

    @Test
    void snapshotUsesTheServersLimitEvenWhenTheClientHasALowerDefault() {
        BorderConfig.maxRadius = 1800;
        var policy = new IslandPolicy();
        policy.reconcileMembers(Set.of(owner));
        policy.updatePermission(-1, now);
        var snapshot = policy.save(UUID.randomUUID());
        assertEquals(1800, snapshot.getInt("max_radius"));
        assertFalse(snapshot.contains("permission"));
        BorderConfig.maxRadius = 1000;
        var client = new IslandPolicy();
        client.load(snapshot, Set.of(owner));
        assertEquals(1800, client.radius());
        assertEquals(1800, client.travelRadius(now));
    }

    @Test
    void checkoutRechecksTheLimitBeforeWithdrawingAndNeverSellsAPartialOffer() {
        var policy = new IslandPolicy(id -> 20);
        policy.reconcileMembers(Set.of(owner));
        policy.updatePermission(960, now);
        policy.purchase(15);
        assertTrue(policy.canPurchase(5));
        var balance = new AtomicInteger(7000);
        Supplier<Payment> withdraw = () -> {
            balance.addAndGet(-3500);
            return Payment.PAID;
        };
        BorderConfig.maxRadius = 999;
        assertEquals(Status.LIMIT, IslandExpansion.charge(policy, 5, withdraw));
        assertEquals(7000, balance.get());
        assertEquals(15, policy.purchasedRadius());
        assertEquals(995, policy.radius());

        BorderConfig.maxRadius = 1000;
        assertEquals(Status.INSUFFICIENT, IslandExpansion.charge(policy, 5, () -> Payment.INSUFFICIENT));
        assertEquals(Status.FAILED, IslandExpansion.charge(policy, 5, () -> Payment.FAILED));
        assertEquals(15, policy.purchasedRadius());
        assertEquals(Status.BOUGHT, IslandExpansion.charge(policy, 5, withdraw));
        assertEquals(3500, balance.get());
        assertEquals(20, policy.purchasedRadius());
        assertEquals(1000, policy.radius());
        assertEquals(Status.LIMIT, IslandExpansion.charge(policy, 1, () -> fail("Already at the limit")));
    }
}
