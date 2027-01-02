package ru.spark108.skyblock.config.common;

import org.moddingx.libx.config.Config;
import org.moddingx.libx.config.validate.IntRange;

import java.util.List;

public class BorderConfig {
    public enum Mode { HARD_BORDER, SOFT_BORDER, BUILD_ONLY }

    /** Radius is the number of extra blocks per purchase. Price is for the whole offer. */
    public record ExpansionOffer(int radius, double price, String currency) {}

    @Config({"Permanent island expansions. Each entry is one purchase: bonus radius, total price and EconomyAPI currency.",
            "Use auto for the default currency. Multiple offers can have different prices and currencies.",
            "An empty list disables purchases. Only the island owner can pay."})
    public static List<ExpansionOffer> expansionOffers = List.of(
            new ExpansionOffer(1, 1000, "auto"),
            new ExpansionOffer(2, 2000, "auto"),
            new ExpansionOffer(3, 3000, "auto"));

    @Config("Base radius if the owner has no LuckPerms size metadata. Purchased blocks are added to the base.")
    @IntRange(min = 1, max = 29999984)
    public static int defaultRadius = 128;

    @Config("Предельный радиус островов и остальных миров в блоках, кроме спауна. Учитывает все бонусы.")
    @IntRange(min = 1, max = 29999984)
    public static int maxRadius = 1000;

    @Config("Радиус границы спауна в блоках. Устанавливается независимо от максимального радиуса островов.")
    @IntRange(min = 1, max = 29999984)
    public static int spawnRadius = 1000;

    @Config("HARD_BORDER shows a wall and restricts movement, SOFT_BORDER returns players, BUILD_ONLY restricts changes.")
    public static Mode borderMode = Mode.HARD_BORDER;

    @Config("Days to allow dismantling beyond a reduced border. Zero disables the grace period.")
    @IntRange(min = 0, max = 365)
    public static int downgradeGracePeriodDays = 7;

    @Config("Distance in blocks to warn about the boundary.")
    @IntRange(min = 0, max = 128)
    public static int warningDistance = 10;
}
