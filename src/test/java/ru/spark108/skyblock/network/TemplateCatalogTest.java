package ru.spark108.skyblock.network;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import ru.spark108.skyblock.template.TemplateCatalog;
import ru.spark108.skyblock.template.TemplateLoader;
import ru.spark108.skyblock.template.TemplateOffer;
import ru.spark108.skyblock.gui.network.handler.CreateTeamScreenClick;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TemplateCatalogTest {
    private static final List<String> NAMES = List.of("default", "platform", "villa", "diamond_platform");
    private static final TemplateOffer PRICE = new TemplateOffer(1000, "coins", "builtin");
    private static final Map<String, TemplateOffer> PRICES = Map.of("diamond_platform", PRICE);
    private static final Map<String, String> HINTS = Map.of("villa", "Доступно с VIP");

    @Test
    void lockedPreviewsAndHintsSurviveTheWireEvenWithNoGrants() {
        for (Set<String> grants : List.of(Set.<String>of(), Set.of("platform"), Set.copyOf(NAMES))) {
            var message = new UpdateTemplateNamesHandler.Message(new TemplateCatalog(NAMES, grants, HINTS, PRICES));
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                UpdateTemplateNamesHandler.Message.CODEC.encode(buffer, message);
                assertEquals(message, UpdateTemplateNamesHandler.Message.CODEC.decode(buffer));
                assertEquals(0, buffer.readableBytes());
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void permissionChangesInvalidateOnlyTheClientView() {
        List<String> serverNames = List.copyOf(TemplateLoader.getTemplateNames());
        try {
            TemplateLoader.updateClientCatalog(new TemplateCatalog(NAMES, Set.copyOf(NAMES), HINTS, PRICES));
            assertEquals(PRICE, TemplateLoader.clientOffer("diamond_platform"));
            assertTrue(TemplateLoader.clientOffer("platform").free());
            int revision = TemplateLoader.clientRevision();
            assertTrue(TemplateLoader.canUseClient("villa"));
            TemplateLoader.updateClientCatalog(new TemplateCatalog(NAMES, Set.copyOf(NAMES), HINTS, PRICES));
            assertEquals(revision, TemplateLoader.clientRevision());
            TemplateLoader.updateClientCatalog(new TemplateCatalog(NAMES, Set.of(), HINTS, PRICES));
            assertNotEquals(revision, TemplateLoader.clientRevision());
            assertEquals(NAMES, TemplateLoader.clientNames());
            assertFalse(TemplateLoader.canUseClient("villa"));
            assertEquals("Доступно с VIP", TemplateLoader.permissionDescription("villa"));
            assertEquals("", TemplateLoader.permissionDescription("platform"));
            assertEquals(serverNames, TemplateLoader.getTemplateNames());
        } finally {
            TemplateLoader.updateClientCatalog(TemplateCatalog.EMPTY);
        }
    }

    @Test
    void creationCarriesTheConfirmedPriceCurrencyAndProvider() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var request = new CreateTeamScreenClick.Message("Home", "diamond_platform", Optional.empty(), true, false, PRICE);
            CreateTeamScreenClick.Message.CODEC.encode(buffer, request);
            assertEquals(request, CreateTeamScreenClick.Message.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }
}
