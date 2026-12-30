package ru.spark108.skyblock.gui.client.screen.info;

import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.gui.client.screen.MenuLayout;
import ru.spark108.skyblock.protection.IslandExpansion;

import static org.junit.jupiter.api.Assertions.*;

class IslandExpansionScreenTest {
    @Test
    void showsThePriceWithoutRoundingOrScientificNotation() {
        assertEquals("3500", IslandExpansionScreen.amount(3500, "ru_ru"));
        assertEquals("25,75", IslandExpansionScreen.amount(25.75, "ru_ru"));
        assertEquals("0.00001", IslandExpansionScreen.amount(0.00001, "en_us"));
        assertEquals("—", IslandExpansionScreen.amount(Double.NaN, "zh_cn"));
    }

    @Test
    void allOffersFitTwoLinesAndLeaveRoomForNavigation() {
        for (int h = 240; h <= 320; h++) {
            int height = MenuLayout.heightFor(h);
            int step = IslandExpansionScreen.stride(height);
            assertTrue(step - 3 >= 24);
            assertTrue(IslandPagedScreen.FIRST_ROW + IslandExpansion.PAGE_SIZE * step <= height - 29);
        }
    }
}
