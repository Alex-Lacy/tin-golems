package io.github.alexlacy.tingolems.retrieval;

import io.github.alexlacy.tingolems.TinGolems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** What the retrieval menu sends: the server's list of stored items, and the player's clicks on it. */
public final class RetrievalPayloads {
    private RetrievalPayloads() {}

    private static final StreamCodec<RegistryFriendlyByteBuf, RetrievalMenu.Entry> ENTRY = StreamCodec.composite(
            ItemStack.STREAM_CODEC, RetrievalMenu.Entry::stack,
            ByteBufCodecs.VAR_LONG, RetrievalMenu.Entry::count,
            RetrievalMenu.Entry::new);

    /** Server to client: everything the chests in reach hold, and the state of the fire. */
    public record Contents(int containerId, List<RetrievalMenu.Entry> entries, int burn, int burnTotal, int range, int chests) implements CustomPacketPayload {
        public static final Type<Contents> TYPE = new Type<>(TinGolems.id("retrieval_contents"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Contents> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Contents::containerId,
                ENTRY.apply(ByteBufCodecs.collection(ArrayList::new)), Contents::entries,
                ByteBufCodecs.VAR_INT, Contents::burn,
                ByteBufCodecs.VAR_INT, Contents::burnTotal,
                ByteBufCodecs.VAR_INT, Contents::range,
                ByteBufCodecs.VAR_INT, Contents::chests,
                Contents::new);

        @Override
        public Type<Contents> type() {
            return TYPE;
        }
    }

    /** Client to server: a click on one kind of item in the grid. */
    public record Take(int containerId, ItemStack stack, int mode) implements CustomPacketPayload {
        public static final Type<Take> TYPE = new Type<>(TinGolems.id("retrieval_take"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Take> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Take::containerId,
                ItemStack.STREAM_CODEC, Take::stack,
                ByteBufCodecs.VAR_INT, Take::mode,
                Take::new);

        @Override
        public Type<Take> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToClient(Contents.TYPE, Contents.CODEC)
                .playToServer(Take.TYPE, Take.CODEC, RetrievalPayloads::onTake);
    }

    private static void onTake(Take take, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof RetrievalMenu menu && menu.containerId == take.containerId())
            menu.take(player, take.stack(), take.mode());
    }
}
