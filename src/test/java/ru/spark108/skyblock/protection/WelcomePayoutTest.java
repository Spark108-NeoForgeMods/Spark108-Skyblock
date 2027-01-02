package ru.spark108.skyblock.protection;

import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.protection.WelcomePayout.Status;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WelcomePayoutTest {
    private static final UUID PLAYER = UUID.randomUUID();
    private ExpansionEconomy money;

    @Test
    void fillsExistingStacksBeforeEmptySlotsAndSkipsOtherItems() {
        int[] counts = {0, 62, -1, 64, 59, 0};
        assertArrayEquals(new int[]{0, 2, 0, 0, 1, 0}, WelcomePayout.plan(counts, 64, 3));
        assertArrayEquals(new int[]{64, 2, 0, 0, 5, 1}, WelcomePayout.plan(counts, 64, 72));
        assertArrayEquals(new int[]{0, 62, -1, 64, 59, 0}, counts);
    }

    @Test
    void declinesAllOfAnItemWhenOnlySomeWouldFit() {
        int[] counts = {15, 16, -1, 0};
        assertNull(WelcomePayout.plan(counts, 16, 18));
        assertArrayEquals(new int[]{15, 16, -1, 0}, counts);
        assertNull(WelcomePayout.plan(counts, 16, Integer.MAX_VALUE));
        assertNull(WelcomePayout.plan(counts, 16, 0));
        assertNull(WelcomePayout.plan(new int[]{-1, 1, 0}, 1, 2));
        assertArrayEquals(new int[]{1, 0, 1}, WelcomePayout.plan(new int[]{0, -1, 0}, 1, 2));
    }

    public static final class Ledger extends ExpansionEconomyTest.Wallet {
        static int transfers;
        static boolean failAfterCredit;

        public static boolean available() { return true; }
        public static String provider() { return "builtin"; }

        public static ExpansionEconomyTest.Result deposit(MinecraftServer server, UUID player, double amount, String currency) {
            transfers++;
            assertEquals(PLAYER, player);
            assertEquals(500, amount);
            assertEquals("coins", currency);
            return new ExpansionEconomyTest.Result(failAfterCredit ? ExpansionEconomyTest.Status.FAILED
                    : ExpansionEconomyTest.Status.OK, amount);
        }
    }

    @BeforeEach
    void setup() throws ReflectiveOperationException {
        Ledger.transfers = 0;
        Ledger.failAfterCredit = false;
        money = new ExpansionEconomy.Api(Ledger.class).current();
    }

    @Test
    void checksNeverCreditAndAutoResolvesToTheProviderCurrency() {
        assertEquals(Status.READY, WelcomePayout.currency(null, PLAYER, money, "auto", 500, false));
        assertEquals(0, Ledger.transfers);
        assertEquals(Status.DELIVERED, WelcomePayout.currency(null, PLAYER, money, "auto", 500, true));
        assertEquals(1, Ledger.transfers);
    }

    @Test
    void badAmountsMissingApiAndUnknownUnitsDoNotCredit() {
        assertEquals(Status.UNAVAILABLE, WelcomePayout.currency(null, PLAYER, null, "coins", 500, true));
        assertEquals(Status.INVALID, WelcomePayout.currency(null, PLAYER, money, "missing", 500, true));
        for (double amount : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY, .5}) {
            assertEquals(Status.INVALID, WelcomePayout.currency(null, PLAYER, money, "coins", amount, true));
        }
        assertEquals(0, Ledger.transfers);
    }

    @Test
    void failedResultAfterCreditRequiresManualReviewInsteadOfRetrying() {
        Ledger.failAfterCredit = true;
        assertEquals(Status.UNCERTAIN, WelcomePayout.currency(null, PLAYER, money, "coins", 500, true));
        assertEquals(1, Ledger.transfers);
    }
}
