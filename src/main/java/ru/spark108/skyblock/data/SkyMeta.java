package ru.spark108.skyblock.data;

import com.google.common.collect.Lists;
import com.google.common.collect.Sets;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import ru.spark108.skyblock.protection.IslandBounds;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class SkyMeta {

    private static final String OWNER_ID = "owner_id";
    private static final String TEAM_ID = "team_id";
    private static final String PREVIOUS_TEAM_IDS = "previous_team_ids";
    private static final String INVITATIONS = "invitations";
    private static final String LAST_HOME_TELEPORT = "last_home_teleport";
    private static final String LAST_SPAWN_TELEPORT = "last_spawn_teleport";
    private static final String LAST_VISIT_TELEPORT = "last_visit_teleport";
    private static final String WELCOME_ACCEPTED = "welcome_accepted";

    private final Set<UUID> previousTeamIds = Sets.newHashSet();
    private final List<UUID> invites = Lists.newArrayList();
    private final SkyblockSavedData data;
    private UUID owner;
    private UUID teamId = SkyblockSavedData.SPAWN_ID;
    private int questRadius;
    private Boolean welcomeAccepted;
    private long lastHomeTeleport;
    private long lastSpawnTeleport;
    private long lastVisitTeleport;

    public static SkyMeta get(SkyblockSavedData data, @Nonnull CompoundTag nbt) {
        return new SkyMeta(data, null).load(nbt);
    }

    static SkyMeta read(SkyblockSavedData data, UUID player, CompoundTag nbt) {
        // The enclosing player record is authoritative, even if its nested copy is stale.
        if (!nbt.hasUUID(TEAM_ID) || !nbt.hasUUID(OWNER_ID) || !player.equals(nbt.getUUID(OWNER_ID))) {
            data.setDirtySilently();
        }
        return new SkyMeta(data, player).load(nbt);
    }

    public SkyMeta(SkyblockSavedData data, UUID owner) {
        this.data = data;
        this.owner = owner;
    }

    @Nonnull
    public UUID getOwner() {
        return this.owner;
    }

    /** A pre-existing player has no welcome flag. Only the initial decision uses the old spawn marker. */
    public boolean needsWelcome(boolean alreadyJoined) {
        if (this.welcomeAccepted == null) {
            this.welcomeAccepted = alreadyJoined;
            if (this.data != null) this.data.setDirtySilently();
        }
        return !this.welcomeAccepted;
    }

    public void acceptWelcome() {
        if (Boolean.TRUE.equals(this.welcomeAccepted)) return;
        this.welcomeAccepted = true;
        if (this.data != null) this.data.setDirtySilently();
    }

    @Nonnull
    public UUID getTeamId() {
        return this.teamId;
    }

    public void setTeamId(@Nonnull UUID id) {
        this.teamId = id;
        if (this.data != null) {
            this.data.setDirtySilently();
        }
    }

    /** Personal quest rewards survive leaving a team and never belong to the team's purchase ledger. */
    public int questRadius() {
        return this.questRadius;
    }

    void addQuestRadius(int blocks) {
        if (blocks <= 0 || blocks >= IslandBounds.MAX_RADIUS) throw new IllegalArgumentException("Invalid quest radius");
        this.questRadius = (int) Math.min(IslandBounds.MAX_RADIUS - 1, (long) this.questRadius + blocks);
        this.data.setDirtySilently();
    }

    public Set<UUID> getPreviousTeamIds() {
        return this.previousTeamIds;
    }

    public void addPreviousTeamId(@Nonnull UUID id) {
        this.previousTeamIds.add(id);
        if (this.data != null) {
            this.data.setDirtySilently();
        }
    }

    public List<UUID> getInvites() {
        return this.invites;
    }

    public void addInvite(@Nonnull UUID teamId) {
        this.invites.add(teamId);
        if (this.data != null) {
            this.data.setDirtySilently();
        }
    }

    public void removeInvite(@Nonnull UUID teamId) {
        this.invites.remove(teamId);
        if (this.data != null) {
            this.data.setDirtySilently();
        }
    }

    public void resetInvites() {
        this.invites.clear();
        if (this.data != null) {
            this.data.setDirtySilently();
        }
    }

    public long getLastTeleport(TeleportType type) {
        return switch (type) {
            case SPAWN -> this.lastSpawnTeleport;
            case HOME -> this.lastHomeTeleport;
            case VISIT -> this.lastVisitTeleport;
        };
    }

    public void setLastTeleport(TeleportType type, long gameTime) {
        switch (type) {
            case SPAWN -> this.lastSpawnTeleport = gameTime;
            case HOME -> this.lastHomeTeleport = gameTime;
            case VISIT -> this.lastVisitTeleport = gameTime;
        }

        if (this.data != null) {
            this.data.setDirtySilently();
        }
    }

    /** A trip on any route starts the shared cooldown, including saves made before the timers were unified. */
    public long lastTeleport() {
        return Math.max(lastHomeTeleport, Math.max(lastSpawnTeleport, lastVisitTeleport));
    }

    public SkyMeta load(@Nonnull CompoundTag nbt) {
        if (this.owner == null) this.owner = nbt.getUUID(OWNER_ID);
        this.teamId = nbt.hasUUID(TEAM_ID) ? nbt.getUUID(TEAM_ID) : SkyblockSavedData.SPAWN_ID;

        this.previousTeamIds.clear();
        for (Tag tag : nbt.getList(PREVIOUS_TEAM_IDS, Tag.TAG_INT_ARRAY)) {
            this.previousTeamIds.add(NbtUtils.loadUUID(tag));
        }

        this.invites.clear();
        for (Tag tag : nbt.getList(INVITATIONS, Tag.TAG_INT_ARRAY)) {
            this.invites.add(NbtUtils.loadUUID(tag));
        }

        this.questRadius = Math.clamp(nbt.getInt("quest_radius"), 0, IslandBounds.MAX_RADIUS - 1);
        this.welcomeAccepted = nbt.contains(WELCOME_ACCEPTED, Tag.TAG_BYTE) ? nbt.getBoolean(WELCOME_ACCEPTED) : null;
        this.lastHomeTeleport = nbt.getLong(LAST_HOME_TELEPORT);
        this.lastSpawnTeleport = nbt.getLong(LAST_SPAWN_TELEPORT);
        this.lastVisitTeleport = nbt.getLong(LAST_VISIT_TELEPORT);

        return this;
    }

    @Nonnull
    public CompoundTag save() {
        CompoundTag nbt = new CompoundTag();
        nbt.putUUID(OWNER_ID, this.owner);
        nbt.putUUID(TEAM_ID, this.teamId);

        ListTag prevTeamIds = new ListTag();
        for (UUID id : this.previousTeamIds) {
            prevTeamIds.add(NbtUtils.createUUID(id));
        }

        ListTag invitationTeams = new ListTag();
        for (UUID id : this.invites) {
            invitationTeams.add(NbtUtils.createUUID(id));
        }

        nbt.put(PREVIOUS_TEAM_IDS, prevTeamIds);
        nbt.put(INVITATIONS, invitationTeams);
        if (this.questRadius > 0) nbt.putInt("quest_radius", this.questRadius);
        if (this.welcomeAccepted != null) nbt.putBoolean(WELCOME_ACCEPTED, this.welcomeAccepted);
        nbt.putLong(LAST_HOME_TELEPORT, this.lastHomeTeleport);
        nbt.putLong(LAST_SPAWN_TELEPORT, this.lastSpawnTeleport);
        nbt.putLong(LAST_VISIT_TELEPORT, this.lastVisitTeleport);
        return nbt;
    }

    public enum TeleportType {
        SPAWN,
        HOME,
        VISIT
    }
}
