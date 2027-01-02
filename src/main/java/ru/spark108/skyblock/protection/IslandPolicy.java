package ru.spark108.skyblock.protection;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import ru.spark108.skyblock.config.common.BorderConfig;
import ru.spark108.skyblock.config.common.ProtectionConfig;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.ToIntFunction;

public final class IslandPolicy {
    public static final List<String> FLAGS = List.of(
            "pvp", "explosions", "mob_griefing", "fire_spread", "hostile_spawns", "peaceful_spawns",
            "guest_doors", "guest_controls", "guest_pickup", "guest_drop", "guest_flight",
            "trusted_build", "trusted_containers", "trusted_machines", "trusted_entities",
            "trusted_buckets", "trusted_pickup", "trusted_drop", "member_invites");

    private final Set<UUID> trusted = new LinkedHashSet<>();
    private final Set<UUID> banned = new LinkedHashSet<>();
    private final Set<String> flags = new HashSet<>(ProtectionConfig.defaults);
    private UUID owner;
    private final ToIntFunction<UUID> ownerRewards;
    private int questBonus;
    private int purchasedBonus;
    private int permissionRadius;
    private int adminRadius;
    private int snapshotMaxRadius;
    private int lastMaxRadius = maxRadius();
    private int radius = Math.min(BorderConfig.defaultRadius, lastMaxRadius);
    private int previousRadius;
    private long graceUntil;

    public IslandPolicy() {
        this(id -> 0);
    }

    public IslandPolicy(ToIntFunction<UUID> ownerRewards) {
        this.ownerRewards = ownerRewards;
    }

    @Nullable public UUID owner() { return owner; }
    public boolean isOwner(UUID player) { return player != null && player.equals(owner); }
    public Set<UUID> trusted() { return Collections.unmodifiableSet(trusted); }
    public Set<UUID> banned() { return Collections.unmodifiableSet(banned); }
    public boolean enabled(String key) { return flags.contains(key); }
    public int maxRadius() { return snapshotMaxRadius > 0 ? snapshotMaxRadius : BorderConfig.maxRadius; }
    private int capped(int value) { return value == IslandBounds.UNLIMITED ? maxRadius() : Math.min(value, maxRadius()); }
    public int radius() { return capped(radius); }
    /** Extra blocks owned by the island, independent of the current owner's permissions. */
    public int purchasedRadius() { return purchasedBonus; }
    public int questRadius() { return questBonus; }
    public int permissionRadius() { return permissionRadius; }
    public int adminRadius() { return adminRadius; }
    public long graceUntil() { return graceUntil; }
    public int travelRadius(long now) { return graceUntil > now ? capped(previousRadius) : radius(); }

    public void reconcileMembers(Set<UUID> members) {
        trusted.removeAll(members);
        banned.removeAll(members);
        if (owner == null || !members.contains(owner)) {
            transfer(members.stream().findFirst().orElse(null));
        }
    }

    void transfer(@Nullable UUID next) {
        if (!Objects.equals(next, owner)) {
            owner = next;
            permissionRadius = 0;
            recalculate(System.currentTimeMillis());
        }
    }

    boolean changeAccess(String action, UUID player) {
        if (isOwner(player)) return false;
        return switch (action) {
            case "ban" -> { trusted.remove(player); yield banned.add(player); }
            case "unban" -> banned.remove(player);
            case "trust" -> !banned.contains(player) && trusted.add(player);
            case "untrust" -> trusted.remove(player);
            default -> false;
        };
    }

    boolean toggle(String key) {
        if (!FLAGS.contains(key)) return false;
        if (!flags.add(key)) flags.remove(key);
        return true;
    }

    boolean updatePermission(int value, long now) {
        boolean changed = permissionRadius != value;
        permissionRadius = value;
        return recalculate(now) || changed;
    }

    void overrideRadius(int value) {
        if (value < -1 || value > IslandBounds.MAX_RADIUS) throw new IllegalArgumentException("Invalid radius");
        adminRadius = value;
        recalculate(System.currentTimeMillis());
    }

    private int baseRadius() {
        return permissionRadius > 0 ? permissionRadius : BorderConfig.defaultRadius;
    }

    public boolean canPurchase(int delta) {
        return delta > 0 && adminRadius == 0 && permissionRadius != IslandBounds.UNLIMITED
                && (long) baseRadius() + purchasedBonus + questBonus + delta <= maxRadius();
    }

    void purchase(int delta) {
        if (!canPurchase(delta)) throw new IllegalArgumentException("Invalid radius increase");
        purchasedBonus += delta;
        recalculate(System.currentTimeMillis());
    }

    public boolean recalculate(long now) {
        int previousQuestBonus = questBonus;
        questBonus = owner == null ? 0 : ownerRewards.applyAsInt(owner);
        // A later rank change may hit the world limit. Keep the bonus for subsequent rank changes.
        int next = adminRadius != 0 ? capped(adminRadius) : permissionRadius == IslandBounds.UNLIMITED ? maxRadius()
                : Math.clamp((long) baseRadius() + purchasedBonus + questBonus, 1, maxRadius());
        int old = radius();
        int oldTravel = previousRadius;
        long oldDeadline = graceUntil;
        previousRadius = capped(previousRadius);
        if (graceUntil <= now || previousRadius <= next) endGrace();
        if (next < old && graceUntil == 0 && BorderConfig.downgradeGracePeriodDays > 0) {
            previousRadius = old;
            graceUntil = now + TimeUnit.DAYS.toMillis(BorderConfig.downgradeGracePeriodDays);
        }
        boolean changed = radius != next || previousQuestBonus != questBonus || lastMaxRadius != maxRadius()
                || previousRadius != oldTravel || graceUntil != oldDeadline;
        lastMaxRadius = maxRadius();
        radius = next;
        return changed;
    }

    private void endGrace() {
        previousRadius = 0;
        graceUntil = 0;
    }

    public CompoundTag save(@Nullable UUID viewer) {
        return save(viewer, false);
    }

    public CompoundTag save(@Nullable UUID viewer, boolean seeAccess) {
        CompoundTag tag = new CompoundTag();
        if (owner != null) tag.putUUID("owner", owner);
        tag.putInt("radius", radius());
        tag.putInt("bonus", purchasedBonus);
        tag.putInt("previous", capped(previousRadius));
        tag.putLong("grace_until", graceUntil);
        if (viewer == null) {
            tag.putInt("permission", permissionRadius);
            tag.putInt("admin", adminRadius);
        } else {
            // Clients do not have other players' metadata. Disk saves derive this value from SkyMeta.
            tag.putInt("owner_quest_radius", questBonus);
            tag.putInt("max_radius", maxRadius());
        }
        CompoundTag settings = new CompoundTag();
        for (String key : FLAGS) settings.putBoolean(key, enabled(key));
        tag.put("flags", settings);
        tag.put("trusted", ids(trusted, seeAccess ? null : viewer));
        tag.put("banned", ids(banned, seeAccess ? null : viewer));
        return tag;
    }

    private ListTag ids(Set<UUID> players, @Nullable UUID viewer) {
        ListTag result = new ListTag();
        for (UUID id : players) {
            if (viewer == null || isOwner(viewer) || viewer.equals(id)) result.add(NbtUtils.createUUID(id));
        }
        return result;
    }

    public void load(CompoundTag tag, Set<UUID> members) {
        boolean fromDisk = tag.contains("permission") && tag.contains("admin");
        snapshotMaxRadius = fromDisk ? 0 : Math.clamp(tag.getInt("max_radius"), 0, IslandBounds.MAX_RADIUS);
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        if (tag.contains("bonus", Tag.TAG_INT)) {
            purchasedBonus = Math.clamp(tag.getInt("bonus"), 0, IslandBounds.MAX_RADIUS - 1);
        } else {
            // Older saves stored an absolute purchased radius, with the original base included.
            int legacy = Math.clamp(tag.getInt("purchased"), BorderConfig.defaultRadius, IslandBounds.MAX_RADIUS);
            purchasedBonus = legacy - BorderConfig.defaultRadius;
        }
        questBonus = Math.clamp(tag.getInt("owner_quest_radius"), 0, IslandBounds.MAX_RADIUS - 1);
        permissionRadius = Math.clamp(tag.getInt("permission"), -1, IslandBounds.MAX_RADIUS);
        adminRadius = Math.clamp(tag.getInt("admin"), -1, IslandBounds.MAX_RADIUS);
        int saved = tag.getInt("radius");
        radius = saved == -1 || saved > 0 && saved <= IslandBounds.MAX_RADIUS ? saved : BorderConfig.defaultRadius;
        previousRadius = tag.getInt("previous");
        graceUntil = tag.getLong("grace_until");
        if (previousRadius != -1 && (previousRadius <= radius || previousRadius > IslandBounds.MAX_RADIUS)) endGrace();
        CompoundTag settings = tag.getCompound("flags");
        for (String key : FLAGS) {
            if (settings.contains(key)) {
                if (settings.getBoolean(key)) flags.add(key);
                else flags.remove(key);
            }
        }
        trusted.clear();
        banned.clear();
        for (Tag id : tag.getList("trusted", Tag.TAG_INT_ARRAY)) trusted.add(NbtUtils.loadUUID(id));
        for (Tag id : tag.getList("banned", Tag.TAG_INT_ARRAY)) banned.add(NbtUtils.loadUUID(id));
        trusted.removeAll(banned);
        reconcileMembers(members);
        // Client snapshots omit both inputs and must keep the server's effective radius.
        if (fromDisk) recalculate(System.currentTimeMillis());
    }
}
