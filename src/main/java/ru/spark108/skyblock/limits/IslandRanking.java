package ru.spark108.skyblock.limits;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import ru.spark108.skyblock.data.SkyblockSavedData;
import ru.spark108.skyblock.data.Team;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** One server-thread snapshot shared by the chat command and the island menu. */
public final class IslandRanking {
    public static final int PAGE_SIZE = 8;
    private static final Map<MinecraftServer, IslandRanking> CACHE = new WeakHashMap<>();
    private static final Comparator<Candidate> ORDER = Comparator.comparingLong(Candidate::score).reversed()
            .thenComparing(Candidate::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Candidate::name)
            .thenComparing(Candidate::team);

    private final long created = System.nanoTime();
    private final List<Entry> rows = new ArrayList<>();
    private final Map<UUID, Entry> byTeam = new HashMap<>();

    record Candidate(UUID team, String name, long score) {}

    /** Public rows contain only the team's place, name and score in hundredths. */
    public record Entry(int rank, String name, long score) {
        public Entry {
            if (rank < 1 || name.isBlank() || score < 0) throw new IllegalArgumentException("Invalid ranking entry");
            if (name.length() > Team.MAX_NAME_LENGTH) {
                // Legacy saves may contain longer names. Don't split a UTF-16 surrogate pair.
                name = name.strip();
                if (name.length() > Team.MAX_NAME_LENGTH) {
                    int end = Team.MAX_NAME_LENGTH - 1;
                    if (Character.isHighSurrogate(name.charAt(end - 1))) end--;
                    name = name.substring(0, end) + "…";
                }
            }
        }
    }

    public record Page(int page, int total, int status, @Nullable Entry mine, List<Entry> entries) {
        public Page {
            if (status < -2 || status > 0 || status != 0 && total != 0
                    || total < 0 || page < 0 || page > (total - 1) / PAGE_SIZE
                    || entries.size() != Math.min(PAGE_SIZE, total - page * PAGE_SIZE)
                    || mine != null && mine.rank() > total) {
                throw new IllegalArgumentException("Invalid ranking page");
            }
            entries = List.copyOf(entries);
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).rank() > page * PAGE_SIZE + i + 1) {
                    throw new IllegalArgumentException("Invalid island rank");
                }
            }
        }
    }

    IslandRanking(Stream<Candidate> candidates) {
        var sorted = candidates.filter(team -> !team.name().isBlank()).sorted(ORDER).toList();
        int rank = 0;
        for (Candidate team : sorted) {
            if (rows.isEmpty() || rows.getLast().score() != team.score()) rank = rows.size() + 1;
            Entry row = new Entry(rank, team.name(), team.score());
            rows.add(row);
            byTeam.put(team.team(), row);
        }
    }

    public static Page page(MinecraftServer server, @Nullable ServerPlayer viewer, int page) {
        int status = IslandCounts.status();
        if (status != 0) {
            CACHE.remove(server);
            return new Page(0, 0, status, null, List.of());
        }
        var data = SkyblockSavedData.get(server.overworld());
        var ranking = CACHE.get(server);
        if (ranking == null || System.nanoTime() - ranking.created >= TimeUnit.SECONDS.toNanos(1)) {
            ranking = new IslandRanking(data.getTeams().stream()
                    .filter(team -> !team.isSpawn() && !team.isEmpty())
                    .map(team -> new Candidate(team.getId(), team.getName(), IslandCounts.score(team.getId()))));
            CACHE.put(server, ranking);
        }
        UUID teamId = viewer == null ? null : data.getOrCreateMetaInfo(viewer).getTeamId();
        return ranking.slice(teamId, page);
    }

    Page slice(@Nullable UUID team, int page) {
        int total = rows.size();
        int current = Math.clamp(page, 0, (total - 1) / PAGE_SIZE);
        int start = current * PAGE_SIZE;
        int end = start + Math.min(PAGE_SIZE, total - start);
        return new Page(current, total, 0, byTeam.get(team), rows.subList(start, end));
    }
}
