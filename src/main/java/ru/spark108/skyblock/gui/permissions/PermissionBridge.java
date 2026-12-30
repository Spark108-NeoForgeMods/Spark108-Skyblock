package ru.spark108.skyblock.gui.permissions;

import ru.spark108.skyblock.api.SkyBlockAPI;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.permissions.PermissionManager;
import ru.spark108.skyblock.protection.IslandAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.EnumMap;
import java.util.Map;

/**
 * Server-authoritative LuckPerms bridge. The client only uses the bit mask sent by the server
 * to enable or hide controls; every action is checked again by its server packet handler.
 */
public final class PermissionBridge {

    public static final PermissionBridge INSTANCE = new PermissionBridge();
    private static final Map<PermissionManager.Permission, Node> BASE_NODES = new EnumMap<>(PermissionManager.Permission.class);
    private static volatile int clientMask;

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
        return SkyBlockAPI.teamManagementEnabled() && IslandAccess.has(player, node.key);
    }

    public static boolean canManage(Player player, Team team, Node action) {
        if (team.isSpawn()) return false;
        if (has(player, Node.ADMIN)) return true;
        if (!team.hasPlayer(player) || !has(player, action)) return false;
        return team.policy().isOwner(player.getUUID())
                || (action == Node.INVITES && team.policy().enabled("member_invites"));
    }

    public static boolean canVisit(Player player, Team team) {
        if (player instanceof ServerPlayer serverPlayer) {
            return IslandAccess.canVisit(serverPlayer, team);
        }
        return has(player, Node.ISLAND_BYPASS) || (!team.policy().banned().contains(player.getUUID())
                && (team.allowsVisits() || team.policy().trusted().contains(player.getUUID())));
    }

    public static int snapshot(ServerPlayer player) {
        int mask = 0;
        for (Node node : Node.values()) {
            if (node == Node.ISLAND_BYPASS ? IslandAccess.bypass(player) : has(player, node)) {
                mask |= node.mask();
            }
        }
        return mask;
    }

    public static void setClientMask(int mask) {
        clientMask = mask;
    }

    public enum Node {
        OPEN("ru.spark108.skyblockgui.open"),
        CREATE("ru.spark108.skyblockgui.create"),
        TELEPORT_HOME("ru.spark108.skyblockgui.teleport.home"),
        TELEPORT_SPAWN("ru.spark108.skyblockgui.teleport.spawn"),
        TELEPORT_VISIT("ru.spark108.skyblockgui.teleport.visit"),
        TELEPORT_CROSS_DIMENSIONS("ru.spark108.skyblockgui.teleport.cross-dimensions"),
        SETTINGS("ru.spark108.skyblockgui.team.settings"),
        INVITES("ru.spark108.skyblockgui.team.invites"),
        JOIN_REQUESTS("ru.spark108.skyblockgui.team.join-requests"),
        MEMBERS("ru.spark108.skyblockgui.team.members"),
        LEAVE("ru.spark108.skyblockgui.team.leave"),
        DELETE("ru.spark108.skyblockgui.team.delete"),
        EDIT_SPAWNS("ru.spark108.skyblockgui.team.spawns"),
        ADMIN("ru.spark108.skyblockgui.admin"),
        ISLAND_BYPASS("ru.spark108.skyblock.admin.bypass");

        private final String key;

        Node(String key) {
            this.key = key;
        }

        public String key() {
            return this.key;
        }

        public int mask() {
            return 1 << this.ordinal();
        }
    }
}
