package ru.spark108.skyblock.protection;

import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.protection.TemplatePurchase.Status;
import ru.spark108.skyblock.template.TemplateOffer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class TemplatePurchaseTest {
    private static final UUID PLAYER = UUID.randomUUID();
    private ExpansionEconomy.Api api;
    private TemplateOffer offer;

    record Transfer(UUID player, double amount, String currency) {}

    public static final class Ledger extends ExpansionEconomyTest.Wallet {
        static final List<Transfer> transfers = new ArrayList<>();
        static String provider, unit;
        static boolean refuseDeposit;

        public static String provider() { return provider; }
        public static boolean available() { return provider != null; }
        public static String currency(String requested) {
            return "auto".equals(requested) || requested.equals(unit) ? unit : null;
        }
        public static ExpansionEconomyTest.Result withdraw(MinecraftServer server, UUID player, double amount, String currency) {
            if (amount > 100) return new ExpansionEconomyTest.Result(ExpansionEconomyTest.Status.INSUFFICIENT_FUNDS, 100);
            transfers.add(new Transfer(player, -amount, currency));
            return new ExpansionEconomyTest.Result(ExpansionEconomyTest.Status.OK, 100 - amount);
        }
        public static ExpansionEconomyTest.Result deposit(MinecraftServer server, UUID player, double amount, String currency) {
            if (refuseDeposit) return new ExpansionEconomyTest.Result(ExpansionEconomyTest.Status.FAILED, 0);
            transfers.add(new Transfer(player, amount, currency));
            return new ExpansionEconomyTest.Result(ExpansionEconomyTest.Status.OK, 100);
        }
    }

    @BeforeEach
    void setup() throws ReflectiveOperationException {
        Ledger.transfers.clear();
        Ledger.provider = "builtin";
        Ledger.unit = "coins";
        Ledger.refuseDeposit = false;
        api = new ExpansionEconomy.Api(Ledger.class);
        offer = TemplatePurchase.quote(45, "auto", api.current());
    }

    private TemplatePurchase.Result<String> buy(TemplateOffer price, Supplier<String> create) {
        return TemplatePurchase.purchase(null, PLAYER, price, create, api::current);
    }

    @Test
    void freeTemplatesNeverConsultTheEconomy() {
        assertSame(TemplateOffer.FREE, TemplatePurchase.quote(0, "auto"));
        var result = TemplatePurchase.purchase(null, PLAYER, TemplateOffer.FREE, () -> "created",
                () -> fail("Free creation does not require EconomyAPI"));
        assertEquals(Status.SUCCESS, result.status());
        assertEquals("created", result.value());
        assertTrue(Ledger.transfers.isEmpty());
    }

    @Test
    void invalidPricesUnknownCurrencyAndMissingRefundMethodStayClosed() throws ReflectiveOperationException {
        var noRefund = new ExpansionEconomy.Api(ExpansionEconomyTest.Wallet.class);
        assertFalse(TemplatePurchase.quote(45, "auto", noRefund.current()).available());
        assertFalse(TemplatePurchase.quote(45, "auto", null).available());
        assertFalse(TemplatePurchase.quote(45, "tokens", api.current()).available());
        for (double invalid : new double[]{-5, 0.1, Double.NaN, Double.POSITIVE_INFINITY}) {
            var rejected = TemplatePurchase.quote(invalid, "auto", api.current());
            assertFalse(rejected.available());
            assertEquals(Status.UNAVAILABLE, buy(rejected, () -> fail("Invalid price")).status());
        }
        assertTrue(Ledger.transfers.isEmpty());
    }

    @Test
    void withdrawsResolvedCurrencyOnceBeforeCreation() {
        assertEquals(new TemplateOffer(45, "coins", "builtin"), offer);
        var result = buy(offer, () -> {
            assertEquals(List.of(new Transfer(PLAYER, -45, "coins")), Ledger.transfers);
            return "created";
        });
        assertEquals(Status.SUCCESS, result.status());
        assertEquals("created", result.value());
        assertEquals(1, Ledger.transfers.size());
    }

    @Test
    void rejectsInsufficientFundsAndStaleProviderWithoutCallingCreation() {
        var expensive = TemplatePurchase.quote(120, "auto", api.current());
        assertEquals(Status.INSUFFICIENT, buy(expensive, () -> fail("Insufficient funds")).status());
        Ledger.provider = "other";
        assertEquals(Status.UNAVAILABLE, buy(offer, () -> fail("Changed provider")).status());
        Ledger.provider = null;
        assertEquals(Status.UNAVAILABLE, buy(offer, () -> fail("Provider unavailable")).status());
        assertTrue(Ledger.transfers.isEmpty());
    }

    @Test
    void nullAndExceptionEachCompensateExactlyOneDebit() {
        var expected = List.of(new Transfer(PLAYER, -45, "coins"), new Transfer(PLAYER, 45, "coins"));
        assertEquals(Status.FAILED, buy(offer, () -> null).status());
        assertEquals(expected, Ledger.transfers);
        Ledger.transfers.clear();
        assertEquals(Status.FAILED, buy(offer, () -> { throw new IllegalStateException("Creation failed"); }).status());
        assertEquals(expected, Ledger.transfers);
    }

    @Test
    void neverRefundsToADifferentProviderOrCurrencyAndReportsFailedDeposits() {
        for (Runnable change : List.<Runnable>of(() -> Ledger.provider = "other", () -> Ledger.unit = "tokens",
                () -> Ledger.refuseDeposit = true)) {
            Ledger.provider = "builtin";
            Ledger.unit = "coins";
            Ledger.transfers.clear();
            var result = buy(offer, () -> { change.run(); return null; });
            assertEquals(Status.REFUND_FAILED, result.status());
            assertEquals(List.of(new Transfer(PLAYER, -45, "coins")), Ledger.transfers);
        }
    }
}
