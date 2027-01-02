package ru.spark108.skyblock.protection;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.spark108.skyblock.welcome.WelcomeRewards.Slot;

import javax.annotation.Nullable;
import java.util.UUID;

/** One server-authorized reward position. The caller persists claim progress between positions. */
public final class WelcomePayout {
    private static final Logger LOGGER = LoggerFactory.getLogger(WelcomePayout.class);

    public enum Status { READY, DELIVERED, FULL, UNAVAILABLE, INVALID, UNCERTAIN }

    private WelcomePayout() {}

    public static Status check(ServerPlayer player, Slot slot) {
        return process(player, slot, false);
    }

    public static Status deliver(ServerPlayer player, Slot slot) {
        return process(player, slot, true);
    }

    private static Status process(ServerPlayer player, Slot slot, boolean deliver) {
        if (!player.server.isSameThread() || !player.isAlive() || player.isRemoved()) return Status.UNAVAILABLE;
        try {
            if (slot.isCurrency()) {
                return currency(player.server, player.getUUID(), ExpansionEconomy.current(), slot.currency(), slot.amount(), deliver);
            }
            return items(player, slot, deliver);
        } catch (RuntimeException | LinkageError error) {
            LOGGER.error("Welcome reward error for {} (delivery={}, reward={})", player.getUUID(), deliver, slot, error);
            return deliver ? Status.UNCERTAIN : Status.UNAVAILABLE;
        }
    }

    static Status currency(MinecraftServer server, UUID player, @Nullable ExpansionEconomy money,
                           String requested, double amount, boolean deliver) {
        if (!Double.isFinite(amount) || amount <= 0 || requested == null || requested.isBlank()) return Status.INVALID;
        if (money == null || !money.canRefund()) return Status.UNAVAILABLE;
        String unit = money.currency(requested.strip());
        if (unit == null || !money.validAmount(amount)) return Status.INVALID;
        if (!deliver) return Status.READY;

        return switch (money.credit(server, player, amount, unit)) {
            case PAID -> Status.DELIVERED;
            case UNAVAILABLE -> Status.UNAVAILABLE;
            case INVALID -> Status.INVALID;
            case UNCERTAIN -> {
                LOGGER.error("Cannot verify welcome credit of {} {} for {} via {}. Check the account before retrying.",
                        amount, unit, player, money.provider());
                yield Status.UNCERTAIN;
            }
        };
    }

    private static Status items(ServerPlayer player, Slot slot, boolean deliver) {
        if (slot.count() <= 0 || slot.item() == null) return Status.INVALID;
        ResourceLocation id = ResourceLocation.tryParse(slot.item());
        if (id == null) return Status.INVALID;
        var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null) return Status.INVALID;
        ItemStack sample = new ItemStack(item);
        if (sample.isEmpty()) return Status.INVALID;

        var inventory = player.getInventory();
        int[] counts = new int[inventory.items.size()];
        for (int i = 0; i < counts.length; i++) {
            ItemStack stack = inventory.items.get(i);
            boolean usable = inventory.canPlaceItem(i, sample) && (stack.isEmpty()
                    || stack.isStackable() && ItemStack.isSameItemSameComponents(stack, sample));
            counts[i] = usable ? stack.getCount() : -1;
        }
        int[] additions = plan(counts, inventory.getMaxStackSize(sample), slot.count());
        if (additions == null) return Status.FULL;
        if (!deliver) return Status.READY;

        // Build every resulting stack before touching the inventory. No ground drops or creative-mode overflow.
        ItemStack[] replacements = new ItemStack[counts.length];
        for (int i = 0; i < counts.length; i++) {
            if (additions[i] == 0) continue;
            ItemStack base = counts[i] == 0 ? sample : inventory.items.get(i);
            replacements[i] = base.copyWithCount(counts[i] + additions[i]);
            replacements[i].setPopTime(5);
        }
        for (int i = 0; i < replacements.length; i++) {
            if (replacements[i] != null) inventory.setItem(i, replacements[i]);
        }
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
        return Status.DELIVERED;
    }

    /** A negative count marks an incompatible slot. Top up compatible stacks before opening new ones. */
    @Nullable
    static int[] plan(int[] counts, int limit, int amount) {
        if (amount <= 0 || limit <= 0) return null;
        int[] additions = new int[counts.length];
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < counts.length; i++) {
                int count = counts[i];
                if (count < 0 || count >= limit || (pass == 0 ? count == 0 : count != 0)) continue;
                additions[i] = Math.min(amount, limit - count);
                amount -= additions[i];
                if (amount == 0) return additions;
            }
        }
        return null;
    }
}
