package ru.spark108.skyblock.gui.network.handler;

import ru.spark108.skyblock.template.ConfiguredTemplate;
import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.client.screen.CreateTeamScreen;
import ru.spark108.skyblock.gui.client.screen.ThemePickerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;

public class SendTemplateToClient extends PacketHandler<SendTemplateToClient.Message> {

    public static final CustomPacketPayload.Type<SendTemplateToClient.Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("send_template_to_client"));

    public SendTemplateToClient() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        var current = Minecraft.getInstance().screen;
        if (current instanceof ThemePickerScreen picker) current = picker.parent();
        if (current instanceof CreateTeamScreen screen) {
            screen.addStructureToCache(msg.name, msg.template);
        }
    }

    public record Message(String name, ConfiguredTemplate template) implements CustomPacketPayload {

        public static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeUtf(msg.name);
                    buffer.writeNbt(msg.template.write(new CompoundTag()));
                }, buffer -> new Message(buffer.readUtf(), ConfiguredTemplate.fromTag((CompoundTag) buffer.readNbt(NbtAccounter.unlimitedHeap())))
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return SendTemplateToClient.TYPE;
        }
    }
}
