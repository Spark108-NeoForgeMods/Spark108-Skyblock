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

    BiomePicker(Font font, int x, int y, Set<ResourceLocation> ids, @Nullable ResourceLocation current,
                boolean editable, Consumer<ResourceLocation> select, Consumer<Button> add) {
        this.font = font;
        this.current = current;
        this.editable = editable;
        this.all = ids.stream().map(id -> new Entry(id, nameOf(id)))
                .sorted(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id)).toList();
        for (int i = 0; i < PAGE_SIZE; i++) {
            int slot = i;
            Button button = Button.builder(Component.empty(), b -> select.accept(this.matches.get(this.page * PAGE_SIZE + slot).id()))
                    .bounds(x + (i % 2) * 146, y + (i / 2) * 19, 142, 18).build(Ui::button);
            this.slots.add(button);
            add.accept(button);
        }
        this.previous = Button.builder(Component.literal("<"), b -> this.show(this.page - 1))
                .bounds(x, y + 78, 50, 18).build(Ui::button);
        this.next = Button.builder(Component.literal(">"), b -> this.show(this.page + 1))
                .bounds(x + 238, y + 78, 50, 18).build(Ui::button);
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

    private void show(int requestedPage) {
        this.page = Math.clamp(requestedPage, 0, this.pageCount - 1);
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = this.page * PAGE_SIZE + i;
            Button button = this.slots.get(i);
            button.visible = index < this.matches.size();
            if (!button.visible) {
                button.active = false;
                continue;
            }
            Entry entry = this.matches.get(index);
            button.setMessage(Component.literal(TextHelper.shorten(this.font, entry.name, 132)));
            button.active = this.editable && !entry.id.equals(this.current);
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
