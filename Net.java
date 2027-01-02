package com.skyverdict;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public class Net {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(SkyVerdict.ID, "main"), () -> "10", "10"::equals, "10"::equals);

    /** Защита от спама пакетами: одно действие игрока не чаще раза в 5 тиков. */
    private static final Map<UUID, Long> LAST = new HashMap<>();

    private static boolean allowed(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        Long before = LAST.put(player.getUUID(), now);
        return before == null || Math.abs(now - before) >= 5;
    }

    /** Действие с круассаном: 0 - съесть, 1 - огонь. */
    public record Croissant(int action) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(action);
        }

        static Croissant decode(FriendlyByteBuf buf) {
            return new Croissant(buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player != null && allowed(player)) Croissants.action(player, action);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Брошенный круассан: режим (земля, яма, воздух, выстрел), место и кто бросил. */
    public record Deploy(int mode, BlockPos pos, int owner) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(mode);
            buf.writeBlockPos(pos);
            buf.writeVarInt(owner);
        }

        static Deploy decode(FriendlyByteBuf buf) {
            return new Deploy(buf.readVarInt(), buf.readBlockPos(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.skyverdict.client.Deployed.receive(this)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static void send(ServerPlayer player, Deploy msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    public static void croissant(int action) {
        CHANNEL.sendToServer(new Croissant(action));
    }

    /** kind: 0 - катсцена, 1 - тряска камеры, 2 - взрыв, 3 - чёрная дыра, 4 - круассаны с неба. */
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

    /** Выбор оружия из меню (клиент -> сервер). */
    public record Select(int mode) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(mode);
        }

        static Select decode(FriendlyByteBuf buf) {
            return new Select(buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null || !allowed(player)) return;
                for (InteractionHand hand : InteractionHand.values()) {
                    ItemStack stack = player.getItemInHand(hand);
                    if (stack.getItem() instanceof RemoteItem) {
                        stack.getOrCreateTag().putInt("mode", Strike.byIndex(mode).ordinal());
                        return;
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Нажата F с пультом для животных (клиент -> сервер). */
    public record Mark() {
        void encode(FriendlyByteBuf buf) {
        }

        static Mark decode(FriendlyByteBuf buf) {
            return new Mark();
        }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player != null && allowed(player)) StrikeManager.mark(player);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static void mark() {
        CHANNEL.sendToServer(new Mark());
    }

    public static void select(int mode) {
        CHANNEL.sendToServer(new Select(mode));
    }

    public static void register() {
        CHANNEL.registerMessage(2, Mark.class, Mark::encode, Mark::decode, Mark::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Select.class, Select::encode, Select::decode, Select::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(0, Msg.class, Msg::encode, Msg::decode, Msg::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(4, Deploy.class, Deploy::encode, Deploy::decode, Deploy::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(3, Croissant.class, Croissant::encode, Croissant::decode, Croissant::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public static void send(ServerPlayer player, Msg msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }
}
