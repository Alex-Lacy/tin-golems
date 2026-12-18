package io.github.alexlacy.tingolems.golem;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Docks whose golem was killed while the dock's chunk was not loaded. A dock looks itself up here when it loads and
 * removes itself if it is listed.
 */
public final class DockOrphans extends SavedData {
    public static final Codec<DockOrphans> CODEC = Codec.LONG.listOf().xmap(DockOrphans::new, d -> List.copyOf(d.docks));
    public static final SavedDataType<DockOrphans> TYPE = new SavedDataType<>(Identifier.parse("tingolems:dock_orphans"), DockOrphans::new, CODEC);

    private final LongSet docks = new LongOpenHashSet();

    public DockOrphans() {}

    private DockOrphans(List<Long> docks) {
        this.docks.addAll(docks);
    }

    public static DockOrphans of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public void add(BlockPos pos) {
        if (docks.add(pos.asLong())) setDirty();
    }

    /** Whether the dock here lost its golem; the entry is cleared by asking. */
    public boolean take(BlockPos pos) {
        if (!docks.remove(pos.asLong())) return false;
        setDirty();
        return true;
    }
}
