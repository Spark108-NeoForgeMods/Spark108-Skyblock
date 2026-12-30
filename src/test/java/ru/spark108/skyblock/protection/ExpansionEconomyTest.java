package ru.spark108.skyblock.protection;

import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.protection.ExpansionEconomy.Payment;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ExpansionEconomyTest {
    public enum Status { OK, INSUFFICIENT_FUNDS, FAILED }
    public record Result(Status status, double balance) {}

    public static class Wallet {
        static int debits;
        static String active = "builtin";

        public static boolean available() { return active != null; }
        public static String provider() { return active; }
        public static String currency(String requested) {
            return switch (requested) {
                case "auto", "coins" -> "coins";
                case "tokens" -> "tokens";
                default -> null;
            };
        }
        public static boolean validAmount(double value) { return Math.rint(value) == value; }
        public static Result balance(MinecraftServer server, UUID player, String currency) {
            if (currency(currency) == null) return new Result(Status.FAILED, 0);
            return new Result(Status.OK, currency.equals("tokens") ? 100 : 5000);
        }
        public static Result withdraw(MinecraftServer server, UUID player, double amount, String currency) {
            debits++;
            var before = balance(server, player, currency);
            if (before.status() != Status.OK) return before;
            if (amount > before.balance()) return new Result(Status.INSUFFICIENT_FUNDS, before.balance());
            return new Result(Status.OK, before.balance() - amount);
        }
    }

    @Test
    void providerIsReadForEachQuoteAndInvalidCurrenciesNeverFallBackToAuto() throws ReflectiveOperationException {
        var api = new ExpansionEconomy.Api(Wallet.class);
        var quote = api.current();
        assertNotNull(quote);
        assertEquals("coins", quote.currency("auto"));
        assertEquals("tokens", quote.currency("tokens"));
        assertNull(quote.currency("unregistered"));
        assertTrue(quote.validAmount(3500));
        for (double invalid : new double[] { 0, -1, 0.1, Double.NaN, Double.POSITIVE_INFINITY }) {
            assertFalse(quote.validAmount(invalid));
        }
        try {
            Wallet.active = "sdm-economy";
            assertEquals("builtin", quote.provider());
            assertEquals("sdm-economy", api.current().provider());
            Wallet.active = null;
            assertNull(api.current());
        } finally {
            Wallet.active = "builtin";
        }
    }

    @Test
    void debitUsesQuotedCurrencyExactlyOnceAndDistinguishesFailedFromInsufficient() throws ReflectiveOperationException {
        var api = new ExpansionEconomy.Api(Wallet.class);
        UUID account = UUID.randomUUID();
        Wallet.debits = 0;
        assertEquals(100, api.balance(null, account, "tokens"));
        assertTrue(Double.isNaN(api.balance(null, account, "unknown")));
        assertEquals(Payment.INSUFFICIENT, api.withdraw(null, account, 3500, "tokens"));
        assertEquals(Payment.PAID, api.withdraw(null, account, 3500, "coins"));
        assertEquals(Payment.FAILED, api.withdraw(null, account, 1, "unknown"));
        assertEquals(3, Wallet.debits);
    }
}
