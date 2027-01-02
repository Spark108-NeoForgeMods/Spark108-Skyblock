package ru.spark108.skyblock.protection;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.config.common.BorderConfig;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class IslandPolicyTest {
    private final UUID owner = UUID.randomUUID();
    private final UUID member = UUID.randomUUID();
    private final UUID guest = UUID.randomUUID();

    @Test
    void includesExactlyTwoRadiiOnEachAxis() {
        IslandBounds bounds = new IslandBounds(-15, 17, 128);
        assertTrue(bounds.contains(-143, -111));
        assertTrue(bounds.contains(112, 144));
        assertFalse(bounds.contains(-144, 0));
        assertFalse(bounds.contains(113, 0));
        assertFalse(bounds.contains(0, -112));
        assertFalse(bounds.contains(0, 145));
        assertEquals(-142.5, bounds.clampX(-999));
        assertEquals(144.5, bounds.clampZ(999));
        assertTrue(new IslandBounds(0, 0, -1).contains(3000000, -500000));
    }

    @Test
    void largestMetadataWinsAndMinusOneRequestsTheConfiguredMaximum() {
        assertEquals(384, IslandBounds.largest(List.of("128", " 384 ", "256", "NaN", "-2", "30000000")));
        assertEquals(1024, IslandBounds.largest(List.of("512", "1024")));
        assertEquals(-1, IslandBounds.largest(List.of("512", "-1", "1024")));
        assertEquals(0, IslandBounds.largest(List.of("0", "xyz", "-4")));
    }

    @Test
    void migrationUsesFirstSavedMemberAndPreservesTheNewOwner() {
        var policy = new IslandPolicy();
        var members = new LinkedHashSet<>(List.of(owner, member));
        policy.load(new CompoundTag(), members);
        assertTrue(policy.isOwner(owner));
        policy.updatePermission(384, System.currentTimeMillis());
        policy.purchase(96);
        assertEquals(480, policy.radius());
        policy.transfer(member);
        var stored = new IslandPolicy();
        stored.load(policy.save(null), members);
        assertTrue(stored.isOwner(member));
        assertEquals(0, stored.permissionRadius());
        assertEquals(96, stored.purchasedRadius());
        assertEquals(224, stored.radius());
        stored.updatePermission(200, System.currentTimeMillis());
        assertEquals(296, stored.radius());
    }

    @Test
    void purchasesAddToTheCurrentRankEvenIfItFallsBelowTheDefault() {
        var policy = new IslandPolicy();
        long now = System.currentTimeMillis();
        policy.updatePermission(200, now);
        policy.purchase(2);
        policy.purchase(3);
        assertEquals(5, policy.purchasedRadius());
        assertEquals(205, policy.radius());

        policy.updatePermission(120, now);
        assertEquals(125, policy.radius());
        assertEquals(205, policy.travelRadius(now));
        long deadline = policy.graceUntil();
        policy.updatePermission(0, now);
        assertEquals(133, policy.radius());
        assertEquals(deadline, policy.graceUntil());
        policy.updatePermission(200, now);
        assertEquals(205, policy.radius());
        assertEquals(0, policy.graceUntil());
    }

    @Test
    void legacyAbsolutePurchasesMigrateOnceAndDoNotInflateTheBonus() {
        var legacy = new IslandPolicy();
        legacy.reconcileMembers(Set.of(owner));
        var tag = legacy.save(null);
        tag.remove("bonus");
        tag.putInt("purchased", 160);
        tag.putInt("permission", 200);
        tag.putInt("radius", 200);
        var policy = new IslandPolicy();
        policy.load(tag, Set.of(owner));
        assertEquals(32, policy.purchasedRadius());
        assertEquals(232, policy.radius());

        policy.purchase(3);
        var next = policy.save(null);
        assertEquals(35, next.getInt("bonus"));
        assertFalse(next.contains("purchased"));
        policy.load(next, Set.of(owner));
        assertEquals(35, policy.purchasedRadius());
        assertEquals(235, policy.radius());
        tag.putInt("purchased", 100);
        policy.load(tag, Set.of(owner));
        assertEquals(0, policy.purchasedRadius());
        assertEquals(200, policy.radius());
    }

    @Test
    void viewerSeesTheBonusAndServerRadiusWithoutPrivateOverrides() {
        var policy = new IslandPolicy();
        policy.reconcileMembers(Set.of(owner, member));
        policy.updatePermission(200, System.currentTimeMillis());
        policy.purchase(5);
        var view = new IslandPolicy();
        var tag = policy.save(member);
        assertFalse(tag.contains("permission"));
        assertFalse(tag.contains("admin"));
        view.load(tag, Set.of(owner, member));
        assertEquals(5, view.purchasedRadius());
        assertEquals(205, view.radius());
        policy.overrideRadius(90);
        view.load(policy.save(member), Set.of(owner, member));
        assertEquals(5, view.purchasedRadius());
        assertEquals(90, view.radius());
    }

    @Test
    void fixedAndMaximumRadiiBlockPurchasesButPreserveEarlierBonuses() {
        var policy = new IslandPolicy();
        policy.purchase(1);
        policy.overrideRadius(160);
        assertFalse(policy.canPurchase(1));
        assertThrows(IllegalArgumentException.class, () -> policy.purchase(1));
        assertEquals(160, policy.radius());
        policy.overrideRadius(-1);
        assertEquals(BorderConfig.maxRadius, policy.radius());
        assertFalse(policy.canPurchase(1));
        policy.overrideRadius(0);
        policy.updatePermission(-1, System.currentTimeMillis());
        assertEquals(BorderConfig.maxRadius, policy.radius());
        assertFalse(policy.canPurchase(1));
        assertEquals(1, policy.purchasedRadius());
        policy.updatePermission(120, System.currentTimeMillis());
        assertEquals(121, policy.radius());
        assertTrue(policy.canPurchase(1));
    }

    @Test
    void maximumRadiusCannotBeExceededByAnOfferOrAnIncreaseInBaseRadius() {
        var policy = new IslandPolicy();
        assertFalse(policy.canPurchase(0));
        assertFalse(policy.canPurchase(-1));
        assertFalse(policy.canPurchase(Integer.MAX_VALUE));
        int max = BorderConfig.maxRadius;
        policy.updatePermission(max - 5, System.currentTimeMillis());
        assertTrue(policy.canPurchase(5));
        assertFalse(policy.canPurchase(6));
        policy.purchase(5);
        assertEquals(max, policy.radius());
        assertFalse(policy.canPurchase(1));
        assertThrows(IllegalArgumentException.class, () -> policy.purchase(Integer.MAX_VALUE));
        policy.updatePermission(max - 1, System.currentTimeMillis());
        assertEquals(max, policy.radius());
        policy.updatePermission(0, System.currentTimeMillis());
        assertEquals(133, policy.radius());
        assertEquals(5, policy.purchasedRadius());
    }

    @Test
    void onlyTheCurrentOwnersRewardsApplyEvenWhenBothPlayersStayOnTheIsland() {
        var policy = new IslandPolicy(id -> id.equals(owner) ? 20 : id.equals(member) ? 3 : 500);
        policy.reconcileMembers(Set.of(owner));
        policy.reconcileMembers(Set.of(owner, member));
        assertTrue(policy.changeAccess("trust", guest));
        assertEquals(148, policy.radius());
        policy.updatePermission(200, System.currentTimeMillis());
        policy.purchase(5);
        assertEquals(225, policy.radius());
        policy.transfer(member);
        assertEquals(136, policy.radius());
        assertEquals(3, policy.questRadius());
        assertEquals(5, policy.purchasedRadius());
        policy.updatePermission(-1, System.currentTimeMillis());
        assertEquals(BorderConfig.maxRadius, policy.radius());
        policy.transfer(owner);
        assertEquals(153, policy.radius());
        assertEquals(20, policy.questRadius());
        policy.overrideRadius(50);
        assertEquals(50, policy.radius());
        policy.overrideRadius(0);
        policy.updatePermission(BorderConfig.maxRadius - 26, System.currentTimeMillis());
        assertTrue(policy.canPurchase(1));
        assertFalse(policy.canPurchase(2));
    }

    @Test
    void banRemovesTrustAndViewersCannotSeeOtherEntries() {
        var policy = new IslandPolicy();
        policy.reconcileMembers(Set.of(owner));
        assertFalse(policy.changeAccess("ban", owner));
        assertTrue(policy.changeAccess("trust", guest));
        assertTrue(policy.changeAccess("ban", guest));
        assertFalse(policy.changeAccess("trust", guest));
        assertTrue(policy.changeAccess("trust", member));
        assertFalse(policy.toggle("unknown_flag"));
        assertTrue(policy.toggle("trusted_build"));
        var viewer = new IslandPolicy();
        viewer.load(policy.save(member), Set.of(owner));
        assertEquals(Set.of(member), viewer.trusted());
        assertTrue(viewer.banned().isEmpty());
        assertTrue(viewer.enabled("trusted_build"));
        viewer.load(policy.save(owner), Set.of(owner));
        assertEquals(Set.of(guest), viewer.banned());
        viewer.reconcileMembers(Set.of(owner, guest, member));
        assertTrue(viewer.banned().isEmpty());
        assertTrue(viewer.trusted().isEmpty());
    }

    @Test
    void downgradePreservesTravelButDoesNotRenewTheGracePeriod() {
        var policy = new IslandPolicy();
        long now = System.currentTimeMillis();
        policy.updatePermission(512, now);
        policy.updatePermission(256, now);
        long deadline = policy.graceUntil();
        assertTrue(deadline > now);
        policy.updatePermission(0, now + 100);
        assertEquals(deadline, policy.graceUntil());
        assertEquals(128, policy.radius());
        assertEquals(512, policy.travelRadius(deadline - 1));
        assertEquals(128, policy.travelRadius(deadline));
        assertTrue(policy.recalculate(deadline));
        assertEquals(0, policy.graceUntil());
    }

    @Test
    void restoringMaximumAccessAfterAnAdminOverrideEndsGrace() {
        var policy = new IslandPolicy();
        policy.updatePermission(-1, System.currentTimeMillis());
        policy.overrideRadius(64);
        assertEquals(64, policy.radius());
        assertEquals(BorderConfig.maxRadius, policy.travelRadius(System.currentTimeMillis()));
        policy.overrideRadius(0);
        assertEquals(BorderConfig.maxRadius, policy.radius());
        assertEquals(0, policy.graceUntil());
        assertThrows(IllegalArgumentException.class, () -> policy.overrideRadius(-2));
    }
}
