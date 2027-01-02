package ru.spark108.skyblock.welcome;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.spark108.skyblock.data.SkyMeta;
import ru.spark108.skyblock.data.SkyblockSavedData;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WelcomeMetaTest {
    private final UUID player = UUID.randomUUID();

    private static SkyblockSavedData restart(SkyblockSavedData world) {
        return SkyblockSavedData.factory().deserializer().apply(world.save(new CompoundTag(), null), null);
    }

    @Test
    void onlyTheCurrentDeliveryReceiptInSavedPlayerDataConfirmsTheInventory(@TempDir Path directory) throws IOException {
        Path file = directory.resolve(player + ".dat");
        UUID receipt = UUID.randomUUID();
        CompoundTag playerData = new CompoundTag();
        CompoundTag persistent = new CompoundTag();
        playerData.put("NeoForgeData", persistent);
        NbtIo.writeCompressed(playerData, file);
        assertFalse(WelcomeService.savedReceipt(file, receipt));

        persistent.putUUID(WelcomeService.RECEIPT, UUID.randomUUID());
        NbtIo.writeCompressed(playerData, file);
        assertFalse(WelcomeService.savedReceipt(file, receipt));

        persistent.putUUID(WelcomeService.RECEIPT, receipt);
        NbtIo.writeCompressed(playerData, file);
        assertTrue(WelcomeService.savedReceipt(file, receipt));
        assertFalse(WelcomeService.savedReceipt(file, UUID.randomUUID()));
    }

    @Test
    void disconnectBeforeAcknowledgementKeepsTheWelcomeOpenDespiteTheSpawnMarker() {
        var world = SkyblockSavedData.load(new CompoundTag(), true);
        SkyMeta first = world.getOrCreateMetaInfo(player);
        assertTrue(first.needsWelcome(false));
        assertTrue(world.isDirty());
        assertTrue(first.save().contains("welcome_accepted", Tag.TAG_BYTE));
        assertFalse(first.save().getBoolean("welcome_accepted"));

        var restarted = restart(world);
        SkyMeta returning = restarted.getOrCreateMetaInfo(player);
        restarted.setDirty(false);
        assertTrue(returning.needsWelcome(true));
        assertFalse(restarted.isDirty());
        returning.acceptWelcome();
        assertTrue(restarted.isDirty());
        assertTrue(returning.save().getBoolean("welcome_accepted"));
        restarted.setDirty(false);
        returning.acceptWelcome();
        assertFalse(restarted.isDirty());
        assertFalse(restart(restarted).getOrCreateMetaInfo(player).needsWelcome(false));
    }

    @Test
    void legacyPlayersUseTheOldJoinMarkerOnlyOnceAndKeepTheirOtherData() {
        UUID newcomer = UUID.randomUUID();
        UUID invitation = UUID.randomUUID();
        var legacy = SkyblockSavedData.load(new CompoundTag(), true);
        legacy.getOrCreateMetaInfo(player).addInvite(invitation);
        legacy.getOrCreateMetaInfo(newcomer);
        assertFalse(legacy.getOrCreateMetaInfo(player).save().contains("welcome_accepted"));

        var migrated = restart(legacy);
        assertFalse(migrated.getOrCreateMetaInfo(player).needsWelcome(true));
        assertTrue(migrated.getOrCreateMetaInfo(newcomer).needsWelcome(false));
        var restored = restart(migrated);
        assertFalse(restored.getOrCreateMetaInfo(player).needsWelcome(false));
        assertTrue(restored.getOrCreateMetaInfo(newcomer).needsWelcome(true));
        assertTrue(restored.getOrCreateMetaInfo(player).getInvites().contains(invitation));
    }

    @Test
    void invalidLegacyFlagDoesNotSilenceTheFirstWelcome() {
        var world = SkyblockSavedData.load(new CompoundTag(), true);
        CompoundTag malformed = world.getOrCreateMetaInfo(player).save();
        malformed.putString("welcome_accepted", "true");
        SkyMeta restored = SkyMeta.get(world, malformed);
        assertTrue(restored.needsWelcome(false));
        assertTrue(restored.save().contains("welcome_accepted", Tag.TAG_BYTE));
    }
}
