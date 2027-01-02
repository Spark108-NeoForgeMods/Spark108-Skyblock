package ru.spark108.skyblock.gui.permissions;

import ru.spark108.skyblock.api.SkyBlockAPI;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.protection.IslandAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server-authoritative LuckPerms bridge. The client only uses the bit mask sent by the server
 * to enable or hide controls; every action is checked again by its server packet handler.
 */
public final class PermissionBridge {

    public static final PermissionBridge INSTANCE = new PermissionBridge();
    private static final Map<PermissionManager.Permission, Node> BASE_NODES = new EnumMap<>(PermissionManager.Permission.class);
    private static volatile long clientMask;

    static {
        BASE_NODES.put(PermissionManager.Permission.TEAM_CREATE, Node.CREATE);
        BASE_NODES.put(PermissionManager.Permission.TEAM_HANDLE_INVITES, Node.INVITES);
        BASE_NODES.put(PermissionManager.Permission.TEAM_HANDLE_JOIN_REQUESTS, Node.JOIN_REQUESTS);
        BASE_NODES.put(PermissionManager.Permission.TEAM_LEAVE, Node.LEAVE);
        BASE_NODES.put(PermissionManager.Permission.EDIT_SPAWNS, Node.EDIT_SPAWNS);
        BASE_NODES.put(PermissionManager.Permission.TELEPORT_TO_SPAWN, Node.TELEPORT_SPAWN);
        BASE_NODES.put(PermissionManager.Permission.TELEPORT_TO_VISITING_ISLAND, Node.TELEPORT_VISIT);
        BASE_NODES.put(PermissionManager.Permission.TELEPORT_HOME, Node.TELEPORT_HOME);
        BASE_NODES.put(PermissionManager.Permission.TELEPORT_ACROSS_DIMENSIONS, Node.TELEPORT_CROSS_DIMENSIONS);
    }

    private PermissionBridge() {}

    public boolean hasPermission(Player player, PermissionManager.Permission permission) {
        Node node = BASE_NODES.get(permission);
        return has(player, Node.ADMIN) || (node != null && has(player, node));
    }

    public boolean mayBypassLimitation(Player player) {
        return has(player, Node.ADMIN);
    }

    public boolean mayExecuteOpCommand(Player player) {
        return has(player, Node.ADMIN);
    }

    public static boolean has(Player player, Node node) {
        if (player instanceof ServerPlayer serverPlayer) {
            return has(serverPlayer, node);
        }
        return (clientMask & node.mask()) != 0;
    }

    public static boolean has(ServerPlayer player, Node node) {
        if (!SkyBlockAPI.teamManagementEnabled()) return false;
        if (IslandAccess.administrator(player)) return true;
        return granted(player, node)
                || node == Node.OPEN && isModerator(player)
                || node == Node.TELEPORT_VISIT && IslandAccess.has(player, Node.TELEPORT_VISIT.moderation);
    }

    private static boolean granted(ServerPlayer player, Node node) {
        if ((node == Node.OPEN || node == Node.CREATE) && !IslandAccess.luckPermsLoaded()) {
            return !(player instanceof FakePlayer) && (node == Node.OPEN ||
                    PermissionManager.INSTANCE.hasPermission(player, PermissionManager.Permission.TEAM_CREATE));
        }
        return IslandAccess.has(player, node.key, node == Node.EDIT_SPAWNS);
    }

    private static boolean isModerator(Player player) {
        if (!(player instanceof ServerPlayer server)) return (clientMask >>> 32) != 0;
        for (Node node : Node.values()) {
            if (node.moderation != null && IslandAccess.has(server, node.moderation)) return true;
        }
        return false;
    }

    private static boolean current(Player player, Team team) {
        return team.getId().equals(IslandAccess.islandId(player.level().dimension().location()));
    }

    public static boolean canView(Player player, Team team) {
        return !team.isSpawn() && has(player, Node.OPEN) && (team.hasPlayer(player)
                || has(player, Node.ADMIN) || current(player, team) && isModerator(player));
    }

    /** Moderating an island never implies membership, building access or permissions on another island. */
    public static boolean canManage(Player player, Team team, Node action) {
        if (team.isSpawn() || !has(player, Node.OPEN)) return false;
        if (has(player, Node.ADMIN)) return true;
        if (hasManagementRole(player.getUUID(), team, action) && has(player, action)) return true;
        if (action.moderation == null || !current(player, team)) return false;
        return player instanceof ServerPlayer server ? IslandAccess.has(server, action.moderation)
                : (clientMask & action.moderatorMask()) != 0;
    }

    public static Node protectionAction(String action) {
        return switch (action) {
            case "toggle" -> Node.PROTECTION;
            case "transfer" -> Node.TRANSFER;
            default -> Node.ACCESS;
        };
    }

    private static boolean hasManagementRole(UUID player, Team team, Node action) {
        return team.hasPlayer(player) && (team.policy().isOwner(player)
                || (action == Node.INVITES && team.policy().enabled("member_invites")));
    }

    /** Client-side hint only. The server independently checks opening the menu and editing the team. */
    public static boolean canOpenSettings(UUID player, Team team) {
        long mask = clientMask;
        if (team.isSpawn() || (mask & Node.OPEN.mask()) == 0) return false;
        return (mask >>> 32) != 0 || (mask & Node.ADMIN.mask()) != 0
                || ((mask & Node.SETTINGS.mask()) != 0 && hasManagementRole(player, team, Node.SETTINGS));
    }

    public static boolean canVisit(Player player, Team team) {
        if (player instanceof ServerPlayer serverPlayer) {
            return IslandAccess.canVisit(serverPlayer, team);
        }
        return has(player, Node.ISLAND_BYPASS) || (clientMask & Node.TELEPORT_VISIT.moderatorMask()) != 0 || (!team.policy().banned().contains(player.getUUID())
                && (team.allowsVisits() || team.policy().trusted().contains(player.getUUID())));
    }

    // Low 32 bits are ordinary actions. High 32 bits are grants scoped to the current island.
    public static long snapshot(ServerPlayer player) {
        if (!SkyBlockAPI.teamManagementEnabled()) return 0;
        boolean admin = IslandAccess.administrator(player);
        long mask = 0;
        for (Node node : Node.values()) {
            if (admin || (node == Node.ISLAND_BYPASS ? IslandAccess.bypass(player)
                    : granted(player, node))) mask |= node.mask();
            if (!admin && node.moderation != null && IslandAccess.has(player, node.moderation)) {
                mask |= node.moderatorMask() | Node.OPEN.mask();
            }
        }
        if ((mask & Node.TELEPORT_VISIT.moderatorMask()) != 0) {
            mask |= Node.TELEPORT_VISIT.mask();
        }
        return mask;
    }

    public static void setClientMask(long mask) {
        clientMask = mask;
    }

    public enum Node {
        OPEN("ru.spark108.skyblockgui.open"),
        CREATE("ru.spark108.skyblockgui.create"),
        TELEPORT_HOME("ru.spark108.skyblockgui.teleport.home"),
        TELEPORT_SPAWN("ru.spark108.skyblockgui.teleport.spawn"),
        TELEPORT_VISIT("ru.spark108.skyblockgui.teleport.visit", "visit"),
        TELEPORT_CROSS_DIMENSIONS("ru.spark108.skyblockgui.teleport.cross-dimensions"),
        SETTINGS("ru.spark108.skyblockgui.team.settings", "settings"),
        INVITES("ru.spark108.skyblockgui.team.invites", "invites"),
        JOIN_REQUESTS("ru.spark108.skyblockgui.team.join-requests", "join-requests"),
        MEMBERS("ru.spark108.skyblockgui.team.members", "members"),
        LEAVE("ru.spark108.skyblockgui.team.leave"),
        DELETE("ru.spark108.skyblockgui.team.delete", "delete"),
        EDIT_SPAWNS("ru.spark108.skyblockgui.team.spawns", "spawns"),
        PROTECTION(SETTINGS.key, "protection"),
        WORLD(SETTINGS.key, "world"),
        ACCESS(SETTINGS.key, "access"),
        TRANSFER(SETTINGS.key, "transfer"),
        ADMIN("ru.spark108.skyblockgui.admin"),
        ISLAND_BYPASS("ru.spark108.skyblock.admin.bypass");

        private final String key;

        private final String moderation;

        Node(String key) {
            this(key, null);
        }

        Node(String key, String group) {
            this.key = key;
            this.moderation = group == null ? null : "ru.spark108.skyblockgui.moderator." + group;
        }

        long moderatorMask() {
            return 1L << (32 + this.ordinal());
        }

        public String key() {
            return this.key;
        }

        public int mask() {
            return 1 << this.ordinal();
        }
    }
}
