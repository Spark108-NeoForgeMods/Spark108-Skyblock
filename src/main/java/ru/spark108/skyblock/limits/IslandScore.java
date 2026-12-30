package ru.spark108.skyblock.limits;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** An island's points in hundredths. Fallback blocks never need to be identified on the client. */
public record IslandScore(long total, long other, List<Line> entries) {
    public IslandScore {
        entries = List.copyOf(entries);
    }

    public record Line(ResourceLocation block, int count, int unit) {
        public long points() {
            return (long) count * unit;
        }
    }

    static <T> IslandScore from(long total, Map<T, Integer> counts, Map<T, Integer> weights,
                                Map<T, ResourceLocation> named) {
        List<Line> rows = new ArrayList<>();
        long other = total;
        for (var entry : counts.entrySet()) {
            var id = named.get(entry.getKey());
            // A quota may track a block even if it has no individual price.
            if (id == null || entry.getValue() <= 0) continue;
            int price = weights.getOrDefault(entry.getKey(), 0);
            if (price <= 0) continue;
            Line line = new Line(id, entry.getValue(), price);
            rows.add(line);
            other -= line.points();
        }
        rows.sort(Comparator.comparingLong(Line::points).reversed().thenComparing(Line::block));
        return new IslandScore(total, other, rows);
    }
}
