package ru.spark108.skyblock.gui.client.screen.info;

import java.math.BigDecimal;

final class IslandLevelText {
    private IslandLevelText() {}

    static String format(long hundredths, String language) {
        if (hundredths == -1) return "…";
        if (hundredths < 0) return "—";
        String level = BigDecimal.valueOf(hundredths, 2).stripTrailingZeros().toPlainString();
        return language.startsWith("ru_") ? level.replace('.', ',') : level;
    }
}
