package ru.spark108.skyblock.gui.client.screen.info;

import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.gui.network.handler.SyncIslandLimits;

import static org.junit.jupiter.api.Assertions.*;

class IslandLimitsScreenTest {
    @Test
    void displaysUnlimitedForbiddenPendingAndOffIslandSeparately() {
        assertEquals("2 / 5", IslandLimitsScreen.usage(2, 5, true));
        assertEquals("9 / ∞", IslandLimitsScreen.usage(9, -1, true));
        assertEquals("1 / 0", IslandLimitsScreen.usage(1, 0, true));
        assertEquals("… / 1", IslandLimitsScreen.usage(-1, 1, true));
        assertEquals("— / 2", IslandLimitsScreen.usage(1, 2, false));
        assertEquals("— / 2", IslandLimitsScreen.usage(-2, 2, true));
    }

    @Test
    void progressBarClampsOverLimitAndLargeCounts() {
        assertEquals(0, IslandLimitsScreen.fill(-1, 1, 56));
        assertEquals(0, IslandLimitsScreen.fill(10, -1, 56));
        assertEquals(0, IslandLimitsScreen.fill(10, 0, 56));
        assertEquals(1, IslandLimitsScreen.fill(1, Integer.MAX_VALUE, 56));
        assertEquals(28, IslandLimitsScreen.fill(1, 2, 56));
        assertEquals(56, IslandLimitsScreen.fill(Integer.MAX_VALUE, 2, 56));
    }

    @Test
    void pageBoundsAndSpacingFitTheMinimumWindow() {
        assertEquals(1, IslandPagedScreen.pages(0, SyncIslandLimits.PAGE_SIZE));
        assertEquals(1, IslandPagedScreen.pages(6, SyncIslandLimits.PAGE_SIZE));
        assertEquals(2, IslandPagedScreen.pages(7, SyncIslandLimits.PAGE_SIZE));
        assertEquals(2, IslandPagedScreen.pages(12, SyncIslandLimits.PAGE_SIZE));
        assertEquals(3, IslandPagedScreen.pages(13, SyncIslandLimits.PAGE_SIZE));
        for (int height = 232; height <= 268; height++) {
            int stride = IslandLimitsScreen.rowStride(height);
            int detailStride = IslandScoreScreen.rowStride(height - IslandScoreScreen.SUMMARY_HEIGHT);
            assertTrue(detailStride - 2 >= 16);
            assertTrue(63 + SyncIslandLimits.PAGE_SIZE * detailStride + IslandScoreScreen.SUMMARY_HEIGHT <= height - 34);
            int rankStride = IslandTopScreen.stride(height);
            assertTrue(rankStride >= 16);
            assertTrue(63 + ru.spark108.skyblock.limits.IslandRanking.PAGE_SIZE * rankStride <= height - 34);
            assertTrue(stride >= 22);
            assertTrue(63 + SyncIslandLimits.PAGE_SIZE * stride <= height - 34);
        }
    }
}
