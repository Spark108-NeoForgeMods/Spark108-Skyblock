package ru.spark108.skyblock.network;

import ru.spark108.skyblock.SkyBlock;
import ru.spark108.skyblock.gui.network.handler.SyncIslandLevel;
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

public class SkyblockDataUpdateHandler extends PacketHandler<SkyblockDataUpdateHandler.Message> {

    public static final CustomPacketPayload.Type<Message> TYPE = new CustomPacketPayload.Type<>(SkyBlock.getInstance().resource("skyblock_data_update"));

    protected SkyblockDataUpdateHandler() {
        super(TYPE, PacketFlow.CLIENTBOUND, Message.CODEC, HandlerThread.MAIN);
    }

    @Override
    public void handle(Message msg, IPayloadContext ctx) {
        SyncIslandLevel.clear();
        SkyblockSavedData.updateClient(SkyblockSavedData.load(msg.data, msg.data.getBoolean("MultiDimensional")));
    }

    public record Message(CompoundTag data) implements CustomPacketPayload {

        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC = StreamCodec.of(
                (buffer, msg) -> buffer.writeNbt(msg.data),
                buffer -> {
                    Tag tag = buffer.readNbt(NbtAccounter.unlimitedHeap());
                    if (!(tag instanceof CompoundTag data)) throw new IllegalStateException("Invalid SkyBlock snapshot");
                    return new Message(data);
                }
        );

        @Nonnull
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
