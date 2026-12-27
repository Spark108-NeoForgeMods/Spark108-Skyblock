package ru.spark108.skyblock.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;

/** Overrides for a single private dimension. Never store a world clock or a day counter. */
public record IslandWorldSettings(int time, String weather, @Nullable ResourceLocation biome) {
    public static final List<String> WEATHER = List.of("reset", "clear", "rain", "thunder");
    public static final IslandWorldSettings DEFAULT = new IslandWorldSettings(-1, "reset", null);

    public IslandWorldSettings {
        if (time < -1 || time >= 24000 || !WEATHER.contains(weather)) {
            throw new IllegalArgumentException("Invalid island world settings");
        }
    }

    /** Used only for the local sun angle. The world's actual day and game ticks keep advancing. */
    public long skyTime(long physicalTime) {
        return time < 0 ? physicalTime : physicalTime - Math.floorMod(physicalTime, 24000L) + time;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (time >= 0) tag.putInt("time", time);
        if (!weather.equals("reset")) tag.putString("weather", weather);
        if (biome != null) tag.putString("biome", biome.toString());
        return tag;
    }

    public static IslandWorldSettings load(CompoundTag tag) {
        int time = tag.contains("time", Tag.TAG_INT) ? tag.getInt("time") : -1;
        String weather = tag.getString("weather");
        ResourceLocation biome = tag.contains("biome", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("biome")) : null;
        return new IslandWorldSettings(time >= 0 && time < 24000 ? time : -1,
                WEATHER.contains(weather) ? weather : "reset", biome);
    }
}
