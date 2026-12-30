package ru.spark108.skyblock.limits;

import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.data.Team;
import ru.spark108.skyblock.limits.IslandRanking.Candidate;
import ru.spark108.skyblock.limits.IslandRanking.Entry;
import ru.spark108.skyblock.limits.IslandRanking.Page;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class IslandRankingTest {
    private static UUID team(int index) {
        return new UUID(0, index);
    }

    @Test
    void ranksByExactLevelWithStableTieBreaksAndCompetitionPlaces() {
        var ranking = new IslandRanking(Stream.of(
                new Candidate(team(1), "Бета", 306),
                new Candidate(team(2), "альфа", 306),
                new Candidate(team(3), "Гамма", 305),
                new Candidate(team(4), "   ", Long.MAX_VALUE),
                new Candidate(team(5), "Дельта", 0)));
        var page = ranking.slice(team(2), 0);
        assertEquals(4, page.total());
        assertEquals(List.of(new Entry(1, "альфа", 306), new Entry(1, "Бета", 306),
                new Entry(3, "Гамма", 305), new Entry(4, "Дельта", 0)), page.entries());
        assertEquals(page.entries().getFirst(), page.mine());
        assertNull(ranking.slice(team(4), 0).mine());

        var sameName = new IslandRanking(Stream.of(new Candidate(team(2), "x", 1), new Candidate(team(1), "x", 1)));
        var sorted = sameName.slice(team(1), 0);
        assertSame(sorted.entries().getFirst(), sorted.mine());
    }

    @Test
    void tiesCanSpanPagesAndMyPlaceRemainsVisibleElsewhere() {
        var ranking = new IslandRanking(IntStream.rangeClosed(1, 10)
                .mapToObj(i -> new Candidate(team(i), "island" + i, i == 8 || i == 9 ? 93 : 100 - i)));
        var first = ranking.slice(team(10), Integer.MIN_VALUE);
        var last = ranking.slice(team(1), Integer.MAX_VALUE);
        assertEquals(0, first.page());
        assertEquals(8, first.entries().size());
        assertEquals(1, last.page());
        assertEquals(2, last.entries().size());
        assertEquals(7, first.entries().getLast().rank());
        assertEquals(7, last.entries().getFirst().rank());
        assertEquals(new Entry(10, "island10", 90), first.mine());
        assertEquals(first.entries().getFirst(), last.mine());
        assertNull(ranking.slice(null, 1).mine());
    }

    @Test
    void clampsEmptyAndFullPagesAndDoesNotExposeMutableLists() {
        for (int count : new int[]{0, 1, 8, 9, 16, 17}) {
            var ranking = new IslandRanking(IntStream.range(0, count)
                    .mapToObj(i -> new Candidate(team(i), "i" + i, i)));
            var result = ranking.slice(null, Integer.MAX_VALUE);
            assertEquals(0, result.status());
            assertEquals(count, result.total());
            assertEquals(Math.max(0, Math.ceilDiv(count, 8) - 1), result.page());
            assertEquals(count - result.page() * 8, result.entries().size());
            assertThrows(UnsupportedOperationException.class, () -> result.entries().clear());
        }
    }

    @Test
    void invalidPagesAndOldDataDuringACensusAreRejected() {
        var entry = new Entry(1, "Dev", 306);
        var rows = new ArrayList<>(List.of(entry));
        var snapshot = new Page(0, 1, 0, entry, rows);
        rows.clear();
        assertEquals(List.of(entry), snapshot.entries());
        for (int status : new int[]{-1, -2}) {
            assertEquals(status, new Page(0, 0, status, null, List.of()).status());
            assertThrows(IllegalArgumentException.class, () -> new Page(0, 1, status, entry, List.of(entry)));
            assertThrows(IllegalArgumentException.class, () -> new Page(0, 0, status, entry, List.of()));
        }
        assertThrows(IllegalArgumentException.class, () -> new Page(0, 0, -3, null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Page(1, 1, 0, null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Page(0, 1, 0, null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Page(0, 1, 0, null, List.of(new Entry(2, "Dev", 1))));
        assertThrows(IllegalArgumentException.class, () -> new Entry(1, "Dev", -2));
    }

    @Test
    void historicalNamesFitTheWireFormatAndChatLevelsStayExact() {
        String old = "a".repeat(Team.MAX_NAME_LENGTH - 2) + "🌳extra";
        assertEquals("a".repeat(Team.MAX_NAME_LENGTH - 2) + "…", new Entry(1, old, 0).name());
        assertEquals("3,06", TopCommand.level(306));
        assertEquals("1,1", TopCommand.level(110));
        assertEquals("0", TopCommand.level(0));
        assertEquals("92233720368547758,07", TopCommand.level(Long.MAX_VALUE));
    }
}
