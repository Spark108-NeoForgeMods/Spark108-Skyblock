package ru.spark108.skyblock.world.chunkgenerators;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.FeatureSorter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SafeFeatureOrderTest {

    @Test
    void preservesVanillaResultAndPropagatesUnrelatedErrors() {
        List<FeatureSorter.StepFeatureData> vanilla = List.of();
        assertSame(vanilla, SafeFeatureOrder.resolve(() -> vanilla, null, null, null));
        var error = new IllegalStateException("Missing biome");
        assertSame(error, assertThrows(IllegalStateException.class,
                () -> SafeFeatureOrder.resolve(() -> { throw error; }, null, null, null)));
    }

    @Test
    void conflictingOrdersKeepDistinctIdentityIndicesAndSeparateSteps() {
        record Feature(String name) {}
        var a = Holder.direct(new Feature("same"));
        var b = Holder.direct(new Feature("same"));
        List<List<HolderSet<Feature>>> biomes = List.of(
                List.of(HolderSet.direct(a, b)), List.of(HolderSet.direct(b, a), HolderSet.direct(b)));
        var order = SafeFeatureOrder.orderedSteps(biomes);
        assertEquals(2, order.size());
        assertEquals(2, order.getFirst().size());
        assertSame(a.value(), order.getFirst().get(0));
        assertSame(b.value(), order.getFirst().get(1));
        assertEquals(1, order.getLast().size());
        assertSame(b.value(), order.getLast().getFirst());
    }
}
