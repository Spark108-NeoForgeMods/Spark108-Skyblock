package ru.spark108.skyblock.compat.heracles;

import ru.spark108.skyblock.util.SkyPaths;
import earth.terrarium.heracles.api.client.settings.CustomizableQuestElementSettings;
import earth.terrarium.heracles.api.client.settings.Setting;
import earth.terrarium.heracles.api.client.settings.SettingInitializer;
import earth.terrarium.olympus.client.components.textbox.autocomplete.AutocompleteTextBox;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Supplier;

public class SpreadTaskSettings implements SettingInitializer<SpreadLocationTask>, CustomizableQuestElementSettings<SpreadLocationTask> {

    public static final SpreadTaskSettings INSTANCE = new SpreadTaskSettings();
    private static final MyAutocompleteTextSetting SPREAD_SETTING = new MyAutocompleteTextSetting(
            () -> {
                try {
                    return Files.list(SkyPaths.SPREADS_DIR)
                            .filter(s -> s.toString().endsWith(".nbt") || s.toString().endsWith(".snbt"))
                            .filter(Files::isRegularFile)
                            .map(s -> {
                                String fileName = SkyPaths.SPREADS_DIR.relativize(s).toString();
                                int extensionMarker = fileName.lastIndexOf('.');
                                if (extensionMarker > 0) {
                                    fileName = fileName.substring(0, extensionMarker);
                                }

                                return fileName;
                            })
                            .toList();
                } catch (IOException e) {
                    return new ArrayList<>();
                }
            },
            (text, item) -> {
                String[] keywords = text.split("\\|");
                for (String keyword : keywords) {
                    if (item.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT)) && !item.equalsIgnoreCase(keyword)) {
                        return true;
                    }
                }

                return false;
            },
            s -> s.contains("|") ? s : s.strip()
    );

    @Override
    public CreationData create(@Nullable SpreadLocationTask task) {
        CreationData data = CustomizableQuestElementSettings.super.create(task);
        data.put("spread", SpreadTaskSettings.SPREAD_SETTING, task == null ? "" : String.join("|", task.predicate().getSpreads()));
        return data;
    }


    @Override
    public SpreadLocationTask create(String id, SpreadLocationTask task, Data data) {
        return this.create(task, data, (title, icon) -> {
            String[] spreads = data.get("spread", SpreadTaskSettings.SPREAD_SETTING).orElse("").split("\\|");
            SpreadPredicate predicate;
            if (spreads.length == 0) {
                predicate = SpreadPredicate.ALWAYS_TRUE;
            } else {
                predicate = SpreadPredicate.create(Arrays.asList(spreads));
            }

            return new SpreadLocationTask(id, title, icon, predicate);
        });
    }

    // Mainly copied from parent class
    private record MyAutocompleteTextSetting(Supplier<List<String>> suggestions, BiPredicate<String, String> filter, Function<String, String> mapper)
            implements Setting<String, AutocompleteTextBox<String>> {

        @Override
        public AutocompleteTextBox<String> createWidget(@Nullable AutocompleteTextBox<String> old, int width, String value) {
            return new MyAutocompleteEditBox(old, this.mapper.apply(value), width, 11, this.suggestions.get(), this.filter, this.mapper);
        }

        @Override
        public String getValue(AutocompleteTextBox<String> widget) {
            return widget.value();
        }
    }

    // Mainly copied from parent class
    private static class MyAutocompleteEditBox extends AutocompleteTextBox<String> {

        private final List<String> suggestions;
        private final Function<String, String> mapper;

        public MyAutocompleteEditBox(@Nullable AutocompleteTextBox<String> old, String value, int width, int height, List<String> suggestions, BiPredicate<String, String> filter, Function<String, String> mapper) {
            super(old, value, width, height, suggestions, filter, mapper);
            this.suggestions = new ArrayList<>(suggestions);
            this.mapper = mapper;
        }

        @Override
        public String value() {
            String text = this.getRawValue();
            String[] parts = text.split("\\|");

            Set<String> toKeep = new HashSet<>();
            for (String part : parts) {
                for (String suggestion : this.suggestions) {
                    if (this.mapper.apply(suggestion).equals(part.strip())) {
                        toKeep.add(part);
                        break;
                    }
                }
            }

            if (toKeep.isEmpty()) {
                return null;
            }

            return String.join("|", toKeep);
        }

    }
}
