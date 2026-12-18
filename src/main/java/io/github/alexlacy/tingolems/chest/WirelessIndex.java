package io.github.alexlacy.tingolems.chest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.alexlacy.tingolems.TinGolems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Every wireless tin chest of one dimension, loaded or not, with what each held when its chunk last unloaded. Saved
 * with the world, so a retrieval block with Range Card IV can list chests anywhere in its owner's domain. The live
 * {@link ChestIndex} still serves everything in loaded chunks.
 */
public final class WirelessIndex extends SavedData {
    /** One chest's place and its last known contents. */
    public record Entry(BlockPos pos, List<ItemStack> items) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Entry::pos),
                ItemStack.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Entry::items)
        ).apply(i, Entry::new));
    }

    public static final Codec<WirelessIndex> CODEC = Entry.CODEC.listOf().xmap(WirelessIndex::new, w -> List.copyOf(w.chests.values()));
    public static final SavedDataType<WirelessIndex> TYPE = new SavedDataType<>(TinGolems.id("wireless_chests"), WirelessIndex::new, CODEC);

    private final Map<BlockPos, Entry> chests = new HashMap<>();

    public WirelessIndex() {}

    private WirelessIndex(List<Entry> entries) {
        for (Entry e : entries) chests.put(e.pos(), e);
    }

    public static WirelessIndex of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /** Notes the chest and what it holds now (when its chunk loads or unloads). */
    public void record(TinChestBlockEntity chest) {
        List<ItemStack> items = new ArrayList<>();
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            ItemStack s = chest.getItem(slot);
            if (!s.isEmpty()) items.add(s.copy());
        }
        BlockPos pos = chest.getBlockPos().immutable();
        chests.put(pos, new Entry(pos, List.copyOf(items)));
        setDirty();
    }

    /** The chest is gone (broken, or no longer wireless). */
    public void forget(BlockPos pos) {
        if (chests.remove(pos) != null) setDirty();
    }

    public List<Entry> all() {
        return List.copyOf(chests.values());
    }
}
