package ru.spark108.skyblock.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.gui.permissions.PermissionBridge;
import ru.spark108.skyblock.gui.permissions.PermissionBridge.Node;
import ru.spark108.skyblock.world.IslandPos;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class IslandNameHudTest {
    @Test
    void ownerTakesPrecedenceOverMembershipAndMembershipOverTrust() {
        assertEquals(0xFFC789FF, IslandNameHud.roleColor(true, true, false));
        assertEquals(0xFF63E680, IslandNameHud.roleColor(false, true, true));
        assertEquals(0xFFFFA33D, IslandNameHud.roleColor(false, false, true));
        assertEquals(0xFFFF6262, IslandNameHud.roleColor(false, false, false));
    }

    @Test
    void teamNamesCannotOverrideTheRoleColorOrAddLines() {
        assertEquals("Sky Team", IslandNameHud.plainName(" §aSky\n§5Team§r "));
        assertEquals("", IslandNameHud.plainName("§4§l"));
    }

    @AfterEach
    void clearPermissions() {
        PermissionBridge.setClientMask(0);
    }

    @Test
    void hintNeedsBothMenuAccessAndManagementOfTheCurrentIsland() {
        var data = SkyblockSavedData.load(new CompoundTag(), true);
        Team island = new Team(data, IslandPos.CENTERED);
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        UUID visitor = UUID.randomUUID();
        island.getPlayers().add(owner);
        island.getPlayers().add(member);
        island.policy().reconcileMembers(island.getPlayers());

        PermissionBridge.setClientMask(Node.OPEN.mask() | Node.SETTINGS.mask());
        assertTrue(PermissionBridge.canOpenSettings(owner, island));
        assertFalse(PermissionBridge.canOpenSettings(member, island));
        assertFalse(PermissionBridge.canOpenSettings(visitor, island));
        PermissionBridge.setClientMask(Node.OPEN.mask());
        assertFalse(PermissionBridge.canOpenSettings(owner, island));
        PermissionBridge.setClientMask(Node.SETTINGS.mask());
        assertFalse(PermissionBridge.canOpenSettings(owner, island));
        PermissionBridge.setClientMask(Node.OPEN.mask() | Node.ADMIN.mask());
        assertTrue(PermissionBridge.canOpenSettings(visitor, island));
        assertFalse(PermissionBridge.canOpenSettings(visitor, new Team(data, IslandPos.CENTERED, SkyblockSavedData.SPAWN_ID)));
        PermissionBridge.setClientMask(0);
        assertFalse(PermissionBridge.canOpenSettings(visitor, island));
    }

    @Test
    void hintUsesTheProvidedLocalizedBindingAndKeepsPunctuationVisible() {
        for (String name : new String[]{".", "Ctrl + G", "Кнопка мыши 4"}) {
            var hint = IslandNameHud.managementHint(Component.literal(name));
            var contents = assertInstanceOf(TranslatableContents.class, hint.getContents());
            assertEquals("screen.spark108_skyblock.gui.text.manage_hint", contents.getKey());
            assertEquals("[" + name + "]", ((Component) contents.getArgs()[0]).getString());
        }
    }

    @Test
    void leavesRoomForTheHintAndWrapsLongBindingsInsteadOfHidingTheIslandName() {
        assertEquals(106, IslandNameHud.nameBudget(296, 0, 0));
        assertEquals(78, IslandNameHud.nameBudget(296, 210, 8));
        assertEquals(106, IslandNameHud.nameBudget(296, 320, 8));
    }
}
