package ru.spark108.skyblock.network;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.data.SkyblockSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import org.moddingx.libx.network.PacketHandler;

import javax.annotation.Nonnull;
import java.util.UUID;

public class SkyblockDataUpdateHandler extends PacketHandler<SkyblockDataUpdateHandler.Message> {

    public static final CustomPacketPayload.Type<Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("skyblock_data_update"));

    protected SkyblockDataUpdateHandler() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        SkyblockSavedData.updateClient(msg.data);
    }

    public record Message(SkyblockSavedData data, UUID player) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> {
                    buffer.writeNbt(msg.data.saveForPlayer(msg.player));
                    buffer.writeUUID(msg.player);
                },
                buffer -> {
                    Tag tag = buffer.readNbt(NbtAccounter.unlimitedHeap());
                    if (!(tag instanceof CompoundTag ctag)) {
                        throw new IllegalStateException("There's something weird happening when updating Skyblock data: " + tag);
                    }

                    boolean multiDimensional = ctag.getBoolean("MultiDimensional");
                    SkyblockSavedData data = SkyblockSavedData.load(ctag, multiDimensional);
                    return new SkyblockDataUpdateHandler.Message(data, buffer.readUUID());
                }
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
