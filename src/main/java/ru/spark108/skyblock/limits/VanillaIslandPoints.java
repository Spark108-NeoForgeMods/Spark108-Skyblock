package ru.spark108.skyblock.limits;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class VanillaIslandPoints {
    private static final String RESOURCE = "/spark108_skyblock/vanilla_island_points.json";

    private VanillaIslandPoints() {}

    public static Map<String, Double> defaults() {
        var stream = Objects.requireNonNull(VanillaIslandPoints.class.getResourceAsStream(RESOURCE), RESOURCE);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            Map<String, Double> values = new LinkedHashMap<>();
            JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(entry ->
                    values.put(entry.getKey(), entry.getValue().getAsDouble()));
            return values;
        } catch (IOException error) {
            throw new UncheckedIOException(RESOURCE, error);
        }
    }
}
