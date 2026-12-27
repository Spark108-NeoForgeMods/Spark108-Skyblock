package ru.spark108.skyblock.protection;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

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
    void largestActiveMetadataWinsAndOnlyMinusOneRemovesTheBorder() {
        assertEquals(384, IslandBounds.largest(List.of("128", " 384 ", "256", "NaN", "-2", "30000000")));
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
        policy.purchase(224);
        policy.transfer(member);
        var stored = new IslandPolicy();
        stored.load(policy.save(null), members);
        assertTrue(stored.isOwner(member));
        assertEquals(0, stored.permissionRadius());
        assertEquals(224, stored.radius());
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
    void adminOverridesAndUnlimitedRestorationEndGrace() {
        var policy = new IslandPolicy();
        policy.updatePermission(-1, System.currentTimeMillis());
        policy.overrideRadius(64);
        assertEquals(64, policy.radius());
        assertEquals(-1, policy.travelRadius(System.currentTimeMillis()));
        policy.overrideRadius(0);
        assertEquals(-1, policy.radius());
        assertEquals(0, policy.graceUntil());
        assertThrows(IllegalArgumentException.class, () -> policy.overrideRadius(-2));
    }
}
