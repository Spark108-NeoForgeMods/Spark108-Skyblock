package ru.spark108.skyblock.gui.client.screen.info;

import ru.spark108.skyblock.gui.client.ui.Ui;
import ru.spark108.skyblock.gui.util.ComponentBuilder;
import ru.spark108.skyblock.gui.util.TextHelper;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** Reuses the same buttons when the query changes so the search box keeps focus. */
final class BiomePicker {
    private static final int PAGE_SIZE = 8;

    private final Font font;
    private final List<Entry> all;
    private final List<Button> slots = new ArrayList<>(PAGE_SIZE);
    private final Button previous;
    private final Button next;
    private final boolean editable;
    @Nullable private final ResourceLocation current;
    private List<Entry> matches = List.of();
    private int page;
    private int pageCount;
    private int selectedSlot = -1;

    BiomePicker(Font font, IslandMenu.Grid grid, Set<ResourceLocation> ids, @Nullable ResourceLocation current,
                boolean editable, Consumer<ResourceLocation> select, Consumer<Button> add) {
        this.font = font;
        this.current = current;
        this.editable = editable;
        this.all = ids.stream().map(id -> new Entry(id, nameOf(id)))
                .sorted(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id)).toList();
        for (int i = 0; i < PAGE_SIZE; i++) {
            int slot = i;
            int row = 3 + slot / 2;
            Button button = Ui.segment(grid.x(i % 2, 2), grid.y(row), grid.columnWidth(i % 2, 2), grid.rowHeight(row),
                    Component.empty(), () -> slot == this.selectedSlot,
                    () -> select.accept(this.matches.get(this.page * PAGE_SIZE + slot).id()));
            this.slots.add(button);
            add.accept(button);
        }
        this.previous = Ui.button(grid.left(), grid.y(7), grid.columnWidth(0, 5), grid.rowHeight(7),
                Component.literal("<"), () -> this.movePage(-1));
        this.next = Ui.button(grid.x(4, 5), grid.y(7), grid.columnWidth(4, 5), grid.rowHeight(7),
                Component.literal(">"), () -> this.movePage(1));
        add.accept(this.previous);
        add.accept(this.next);
    }

    static String nameOf(ResourceLocation id) {
        return Component.translatableWithFallback(id.toLanguageKey("biome"), id.toString()).getString();
    }

    void filter(String input, int requestedPage) {
        String query = input.trim().toLowerCase(Locale.ROOT);
        this.matches = query.isEmpty() ? this.all : this.all.stream().filter(entry -> entry.id.toString().contains(query)
                || entry.name.toLowerCase(Locale.ROOT).contains(query)).toList();
        this.pageCount = Math.max(1, (this.matches.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        this.show(requestedPage);
    }

    void movePage(int delta) {
        this.show(this.page + delta);
    }

    private void show(int requestedPage) {
        this.page = Math.clamp(requestedPage, 0, this.pageCount - 1);
        this.selectedSlot = -1;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = this.page * PAGE_SIZE + i;
            Button button = this.slots.get(i);
            button.visible = index < this.matches.size();
            if (!button.visible) {
                button.active = false;
                continue;
            }
            Entry entry = this.matches.get(index);
            button.setMessage(Component.literal(TextHelper.shorten(this.font, entry.name, button.getWidth() - 10)));
            if (entry.id.equals(this.current)) this.selectedSlot = i;
            button.active = this.editable && this.selectedSlot != i;
            String id = entry.id.toString();
            button.setTooltip(Tooltip.create(Component.literal(entry.name.equals(id) ? id : entry.name + "\n" + id)));
        }
        this.previous.active = this.page > 0;
        this.next.active = this.page + 1 < this.pageCount;
    }

    int page() {
        return this.page;
    }

    String pageText() {
        return this.matches.isEmpty() ? ComponentBuilder.text("protection.no_biomes").getString()
                : (this.page + 1) + " / " + this.pageCount;
    }

    private record Entry(ResourceLocation id, String name) {}
}
