package ru.spark108.skyblock.gui.client.screen;

import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.welcome.WelcomeRewards.Status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WelcomeScreenTest {
    @Test
    void rewardCellsUseSpaceWithoutCoveringTheIntroductionOrShortcut() {
        // The smallest standard GUI can show eight body rows plus a two-line shortcut hint.
        assertEquals(8, WelcomeScreen.rowsPerPage(240, 36, 0, 8));
        assertEquals(4, WelcomeScreen.rowsPerPage(240, 36, 50, 9));
        assertEquals(2, WelcomeScreen.rowsPerPage(240, 36, 62, 2));
    }

    @Test
    void longMessagesLeaveRoomForTheHintAndConfirmationAtEveryScale() {
        for (int height : new int[]{240, 250, 280, 360, 540, 1080}) {
            for (int hint : new int[]{30, 36, 48, 60}) {
                for (int reward : new int[]{0, 50, 62}) {
                    int rows = WelcomeScreen.rowsPerPage(height, hint, reward, 1024);
                    assertTrue(rows > 0);
                    int panel = 36 + rows * 12 + 8 + reward + hint + 40;
                    assertTrue(panel <= height - 12 && panel <= 268);
                }
            }
        }
    }

    @Test
    void onlyMembersWithAnUnclaimedReservationCanRequestRewardsOnce() {
        for (Status status : Status.values()) {
            assertEquals(status == Status.RESERVED || status == Status.PENDING,
                    WelcomeScreen.canClaim(status, true, false));
            assertFalse(WelcomeScreen.canClaim(status, false, false));
            assertFalse(WelcomeScreen.canClaim(status, true, true));
        }
    }
}
