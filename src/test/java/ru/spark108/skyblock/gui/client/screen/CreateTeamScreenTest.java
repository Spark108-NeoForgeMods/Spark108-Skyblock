package ru.spark108.skyblock.gui.client.screen;

import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.template.TemplateOffer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static ru.spark108.skyblock.gui.client.screen.CreateTeamScreen.Checkout.*;
import static ru.spark108.skyblock.gui.client.screen.CreateTeamScreen.checkoutStep;

class CreateTeamScreenTest {
    private static final List<String> NAMES = List.of("villa", "platform", "default");
    private static final TemplateOffer PAID = new TemplateOffer(123.25, "coins", "economy");

    @Test
    void startsWithTheFirstAllowedIslandInServerOrder() {
        assertEquals("platform", CreateTeamScreen.previewSelection(null, NAMES, id -> !id.equals("villa")));
        assertEquals("villa", CreateTeamScreen.previewSelection(null, NAMES, id -> true));
    }

    @Test
    void canPreviewAnIslandEvenWhenNoneAreAllowed() {
        assertEquals("villa", CreateTeamScreen.previewSelection(null, NAMES, id -> false));
    }

    @Test
    void revocationDoesNotSilentlyReplaceThePreviewWithADifferentIsland() {
        assertEquals("villa", CreateTeamScreen.previewSelection("villa", NAMES, "default"::equals));
        assertEquals("default", CreateTeamScreen.previewSelection("removed", NAMES, "default"::equals));
    }

    @Test
    void onlyFreeOffersCanBeSentWithoutConfirmation() {
        assertEquals(SEND, checkoutStep(TemplateOffer.FREE, TemplateOffer.FREE, true, false, false));
        assertEquals(CONFIRM, checkoutStep(PAID, PAID, true, false, false));
        assertEquals(SEND, checkoutStep(PAID, PAID, true, false, true));
    }

    @Test
    void aConfirmationIsValidOnlyForTheExactOfferDisplayed() {
        for (TemplateOffer other : List.of(TemplateOffer.FREE, new TemplateOffer(124, "coins", "economy"),
                new TemplateOffer(123.25, "tokens", "economy"), new TemplateOffer(123.25, "coins", "other"))) {
            assertEquals(BLOCKED, checkoutStep(PAID, other, true, false, true));
        }
        assertEquals(BLOCKED, checkoutStep(TemplateOffer.FREE, PAID, true, false, false));
    }

    @Test
    void revocationMissingEconomyAndRepeatClicksBlockEvenConfirmedOrders() {
        var offline = new TemplateOffer(123.25, "coins", "");
        assertEquals(BLOCKED, checkoutStep(offline, offline, true, false, true));
        assertEquals(BLOCKED, checkoutStep(PAID, PAID, false, false, true));
        assertEquals(BLOCKED, checkoutStep(PAID, PAID, true, true, true));
    }
}
