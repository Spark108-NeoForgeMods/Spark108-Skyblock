package ru.spark108.skyblock.template;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Ordered preview list and a snapshot of one player's creation permissions. */
public record TemplateCatalog(List<String> names, Set<String> allowed, Map<String, String> hints,
                              Map<String, TemplateOffer> prices) {
    public static final TemplateCatalog EMPTY = new TemplateCatalog(List.of(), Set.of(), Map.of(), Map.of());

    public TemplateCatalog {
        names = List.copyOf(names);
        allowed = Set.copyOf(allowed);
        hints = Map.copyOf(hints);
        prices = Map.copyOf(prices);
    }

    public TemplateOffer offer(String name) {
        return prices.getOrDefault(name, TemplateOffer.FREE);
    }
}
