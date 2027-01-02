package ru.spark108.skyblock.network;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.template.TemplateCatalog;
import ru.spark108.skyblock.template.TemplateOffer;
import ru.spark108.skyblock.template.TemplateLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

public class UpdateTemplateNamesHandler extends PacketHandler<UpdateTemplateNamesHandler.Message> {

    public static final CustomPacketPayload.Type<UpdateTemplateNamesHandler.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("update_template_names"));

    protected UpdateTemplateNamesHandler() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        TemplateLoader.updateClientCatalog(msg.catalog);
    }

    public record Message(TemplateCatalog catalog) implements CustomPacketPayload {

        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeVarInt(msg.catalog.names().size());
                    for (String name : msg.catalog.names()) {
                        buffer.writeUtf(name);
                        buffer.writeBoolean(msg.catalog.allowed().contains(name));
                        buffer.writeUtf(msg.catalog.hints().getOrDefault(name, ""));
                        TemplateOffer.CODEC.encode(buffer, msg.catalog.offer(name));
                    }
                },
                buffer -> {
                    var names = new ArrayList<String>();
                    var allowed = new HashSet<String>();
                    var hints = new HashMap<String, String>();
                    var prices = new HashMap<String, TemplateOffer>();
                    int size = buffer.readVarInt();
                    for (int i = 0; i < size; i++) {
                        String name = buffer.readUtf();
                        names.add(name);
                        if (buffer.readBoolean()) allowed.add(name);
                        String hint = buffer.readUtf();
                        if (!hint.isBlank()) hints.put(name, hint);
                        TemplateOffer offer = TemplateOffer.CODEC.decode(buffer);
                        if (!offer.free()) prices.put(name, offer);
                    }
                    return new Message(new TemplateCatalog(names, allowed, hints, prices));
                }
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return UpdateTemplateNamesHandler.TYPE;
        }
    }
}
