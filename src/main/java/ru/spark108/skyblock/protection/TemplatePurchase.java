package ru.spark108.skyblock.protection;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.template.TemplateOffer;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Supplier;

/** Debits one server-validated offer and compensates an unsuccessful island creation. */
public final class TemplatePurchase {
    private static final Logger LOGGER = LoggerFactory.getLogger(TemplatePurchase.class);

    public enum Status { SUCCESS, INSUFFICIENT, UNAVAILABLE, FAILED, REFUND_FAILED }
    public record Result<T>(@Nullable T value, Status status) {}

    private TemplatePurchase() {}

    public static TemplateOffer quote(double price, String currency) {
        return price == 0 ? TemplateOffer.FREE : quote(price, currency, ExpansionEconomy.current());
    }

    static TemplateOffer quote(double price, String currency, @Nullable ExpansionEconomy money) {
        if (price == 0) return TemplateOffer.FREE;
        String requested = currency == null ? "" : currency.strip();
        if (requested.length() > IslandExpansion.MAX_CURRENCY) requested = "";
        if (money != null && money.canRefund() && money.validAmount(price) && !requested.isEmpty()) {
            String resolved = money.currency(requested);
            if (resolved != null && resolved.length() <= IslandExpansion.MAX_CURRENCY
                    && resolved.equals(money.currency(resolved))) {
                return new TemplateOffer(price, resolved, money.provider());
            }
        }
        return new TemplateOffer(price, requested, "");
    }

    public static <T> Result<T> purchase(ServerPlayer player, TemplateOffer offer, Supplier<T> create) {
        if (!player.server.isSameThread()) return new Result<>(null, Status.FAILED);
        if (!offer.available()) return new Result<>(null, Status.UNAVAILABLE);
        if (!offer.free() && !SkyblockSavedData.canSavePurchase(player.server)) return new Result<>(null, Status.FAILED);
        return purchase(player.server, player.getUUID(), offer, create, ExpansionEconomy::current);
    }

    static <T> Result<T> purchase(MinecraftServer server, UUID player, TemplateOffer offer,
                                  Supplier<T> create, Supplier<ExpansionEconomy> economy) {
        if (!offer.available()) return new Result<>(null, Status.UNAVAILABLE);
        ExpansionEconomy money = offer.free() ? null : economy.get();
        if (!offer.free()) {
            if (money == null || !offer.equals(quote(offer.price(), offer.currency(), money))) {
                return new Result<>(null, Status.UNAVAILABLE);
            }
            switch (money.withdraw(server, player, offer.price(), offer.currency())) {
                case INSUFFICIENT -> { return new Result<>(null, Status.INSUFFICIENT); }
                case FAILED -> {
                    LOGGER.error("Island payment failed for {}: {}", player, offer);
                    return new Result<>(null, Status.FAILED);
                }
                case PAID -> LOGGER.info("Island payment received from {}: {}", player, offer);
            }
        }

        T value = null;
        boolean refunded = true;
        try {
            value = create.get();
        } catch (RuntimeException | LinkageError error) {
            LOGGER.error("Island creation failed for {}", player, error);
        } finally {
            if (value == null && money != null) {
                refunded = money.deposit(server, player, offer.price(), offer.currency());
                if (refunded) LOGGER.warn("Refunded failed island creation for {}: {}", player, offer);
                else LOGGER.error("Island refund failed, check account {} manually: {}", player, offer);
            }
        }
        if (value != null) return new Result<>(value, Status.SUCCESS);
        return new Result<>(null, refunded ? Status.FAILED : Status.REFUND_FAILED);
    }
}
