package ru.spark108.skyblock.protection;

import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.config.common.BorderConfig;
import ru.spark108.skyblock.config.common.BorderConfig.ExpansionOffer;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class IslandExpansionTest {
    @Test
    void defaultsChargeOneThousandPerBlockInTheDefaultCurrency() {
        assertEquals(List.of(new ExpansionOffer(1, 1000, "auto"), new ExpansionOffer(2, 2000, "auto"),
                new ExpansionOffer(3, 3000, "auto")), IslandExpansion.catalogue(BorderConfig.expansionOffers));
    }

    @Test
    void catalogueKeepsDiscountsOrderAndAlternateCurrenciesForTheSameBonus() {
        var single = new ExpansionOffer(1, 1000, "coins");
        var pack = new ExpansionOffer(5, 3500, "coins");
        var premium = new ExpansionOffer(20, 100, "donate");
        var alternate = new ExpansionOffer(5, 30, "donate");
        var list = IslandExpansion.catalogue(List.of(single, pack, new ExpansionOffer(20, 100, " donate "), alternate));
        assertEquals(List.of(single, pack, premium, alternate), list);
        assertThrows(UnsupportedOperationException.class, list::clear);
    }

    @Test
    void skipsInvalidOffersWithoutSubstitutingTheDefaultCurrencyOrPrice() {
        var rows = Arrays.asList(null, new ExpansionOffer(0, 1, "auto"), new ExpansionOffer(-1, 1, "auto"),
                new ExpansionOffer(IslandBounds.MAX_RADIUS, 1, "auto"), new ExpansionOffer(1, 0, "auto"),
                new ExpansionOffer(1, -1, "auto"), new ExpansionOffer(1, Double.NaN, "auto"),
                new ExpansionOffer(1, Double.POSITIVE_INFINITY, "auto"), new ExpansionOffer(1, 1, null),
                new ExpansionOffer(1, 1, " "), new ExpansionOffer(1, 1, "x".repeat(IslandExpansion.MAX_CURRENCY + 1)));
        assertTrue(IslandExpansion.catalogue(rows).isEmpty());
        assertTrue(IslandExpansion.catalogue(List.of()).isEmpty());
    }

    @Test
    void rejectsMissingRowsOrNonexistentPages() {
        for (int page : new int[]{-1, 0, 1, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> new IslandExpansion.Page(UUID.randomUUID(),
                    page, 1, 128, 0, UUID.randomUUID(), IslandExpansion.Status.READY, List.of()));
        }
    }
}
