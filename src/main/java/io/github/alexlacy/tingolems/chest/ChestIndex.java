package io.github.alexlacy.tingolems.chest;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * Every loaded tin chest of one dimension. A chest adds itself when it is placed or its chunk loads and takes itself
 * out when it is broken or unloads, so golems and retrieval blocks look chests up here and never search the world.
 * Nothing here is saved: the list rebuilds itself as chunks load.
 */
public final class ChestIndex {
    private static final Map<ResourceKey<Level>, ChestIndex> BY_LEVEL = new HashMap<>();

    private final Long2ObjectOpenHashMap<List<TinChestBlockEntity>> byChunk = new Long2ObjectOpenHashMap<>();
    /** Source chests a golem is on its way to empty, so two golems do not walk to the same one. */
    private final Map<BlockPos, Claim> claims = new HashMap<>();
    private long version;
    private int size;

    private record Claim(UUID golem, long until) {}

    public static ChestIndex of(ServerLevel level) {
        return BY_LEVEL.computeIfAbsent(level.dimension(), k -> new ChestIndex());
    }

    /** Forgets everything, when the server stops. */
    public static void clearAll() {
        BY_LEVEL.clear();
    }

    public void add(TinChestBlockEntity chest) {
        List<TinChestBlockEntity> list = byChunk.computeIfAbsent(ChunkPos.pack(chest.getBlockPos()), k -> new ArrayList<>(4));
        if (!list.contains(chest)) {
            list.removeIf(c -> c.getBlockPos().equals(chest.getBlockPos()));
            list.add(chest);
            size++;
            version++;
        }
    }

    public void remove(TinChestBlockEntity chest) {
        long key = ChunkPos.pack(chest.getBlockPos());
        List<TinChestBlockEntity> list = byChunk.get(key);
        if (list != null && list.remove(chest)) {
            size--;
            version++;
            if (list.isEmpty()) byChunk.remove(key);
        }
    }

    /** Goes up whenever a chest is added, removed, relabeled or has its contents changed. */
    public long version() {
        return version;
    }

    public void bump() {
        version++;
    }

    public int size() {
        return size;
    }

    /** Every loaded chest of the dimension. */
    public List<TinChestBlockEntity> all() {
        List<TinChestBlockEntity> out = new ArrayList<>(size);
        for (List<TinChestBlockEntity> list : byChunk.values()) for (TinChestBlockEntity chest : list) if (!chest.isRemoved()) out.add(chest);
        return out;
    }

    /** The chests within the box around a centre: rx to each side on x and z, ry up and down. */
    public List<TinChestBlockEntity> inBox(BlockPos centre, int rx, int ry) {
        List<TinChestBlockEntity> out = new ArrayList<>();
        int minCx = (centre.getX() - rx) >> 4, maxCx = (centre.getX() + rx) >> 4;
        int minCz = (centre.getZ() - rx) >> 4, maxCz = (centre.getZ() + rx) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                List<TinChestBlockEntity> list = byChunk.get(ChunkPos.pack(cx, cz));
                if (list == null) continue;
                for (TinChestBlockEntity chest : list) {
                    BlockPos p = chest.getBlockPos();
                    if (chest.isRemoved()) continue;
                    if (Math.abs(p.getX() - centre.getX()) <= rx && Math.abs(p.getZ() - centre.getZ()) <= rx && Math.abs(p.getY() - centre.getY()) <= ry)
                        out.add(chest);
                }
            }
        }
        return out;
    }

    /** Whether another golem has called this source chest. */
    public boolean claimedByOther(BlockPos pos, UUID golem, long now) {
        Claim claim = claims.get(pos);
        if (claim == null) return false;
        if (claim.until < now) {
            claims.remove(pos);
            return false;
        }
        return !claim.golem.equals(golem);
    }

    public void claim(BlockPos pos, UUID golem, long until) {
        claims.put(pos.immutable(), new Claim(golem, until));
    }

    public void release(BlockPos pos, UUID golem) {
        Claim claim = claims.get(pos);
        if (claim != null && claim.golem.equals(golem)) claims.remove(pos);
    }
}
