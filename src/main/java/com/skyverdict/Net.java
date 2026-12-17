package com.skyverdict;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public class Net {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(SkyVerdict.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    /** kind: 0 - катсцена, 1 - тряска камеры. */
    public record Msg(int kind, int strike, BlockPos pos) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(kind);
            buf.writeVarInt(strike);
            buf.writeBlockPos(pos);
        }

        static Msg decode(FriendlyByteBuf buf) {
            return new Msg(buf.readVarInt(), buf.readVarInt(), buf.readBlockPos());
        }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.skyverdict.client.Cutscene.receive(this)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static void register() {
        CHANNEL.registerMessage(0, Msg.class, Msg::encode, Msg::decode, Msg::handle);
    }

    public static void send(ServerPlayer player, Msg msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }
}
