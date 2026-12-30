package ru.spark108.skyblock.gui.client.screen.info;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IslandLevelTextTest {
    @Test
    void showsTheExactSumWithoutRoundingOrPadding() {
        assertEquals("0", IslandLevelText.format(0, "ru_ru"));
        assertEquals("0,01", IslandLevelText.format(1, "ru_ru"));
        assertEquals("12,34", IslandLevelText.format(1234, "ru_ru"));
        assertEquals("12,3", IslandLevelText.format(1230, "ru_ru"));
        assertEquals("100", IslandLevelText.format(10000, "ru_ru"));
        assertEquals("92233720368547758,07", IslandLevelText.format(Long.MAX_VALUE, "ru_ru"));
        assertEquals("12.34", IslandLevelText.format(1234, "en_us"));
        assertEquals("12.34", IslandLevelText.format(1234, "zh_cn"));
    }

    @Test
    void distinguishesCountingFromUnavailable() {
        assertEquals("…", IslandLevelText.format(-1, "ru_ru"));
        assertEquals("—", IslandLevelText.format(-2, "ru_ru"));
    }
}
