package tingolems.retrieval;

import java.util.UUID;
import java.util.Optional;
import tingolems.domain.Domain;
import tingolems.Content;
import tingolems.chest.TinChestBlockEntity;
import tingolems.chest.WirelessIndex;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/**
 * The retrieval block's menu. Its two real slots are the fuel and the range card. The grid of stored items is not made
 * of slots: the server adds up what the wireless chests in reach hold, sends that list while the menu is open, and
 * takes items out of the chests when the player clicks one. Nothing can be put in.
 */
public class RetrievalMenu extends AbstractContainerMenu {
    public static final int LEFT = 0, RIGHT = 1, SHIFT = 2;
    /** Where things sit, for the menu and the screen alike. The tab with the two slots hangs off the left edge. */
    public static final int TAB = 26, GRID_X = TAB + 8, GRID_Y = 18, COLUMNS = 9, ROWS = 6, CARD_X = 6, CARD_Y = 24, FUEL_X = 6, FUEL_Y = 64,
            INVENTORY_X = TAB + 8, INVENTORY_Y = 140;
    private static final int REFRESH_TICKS = 4, STATUS_TICKS = 100;
    private static final int SPARK = 0x6FA8FF;

    /** One kind of item and how many of it the chests in reach hold between them. */
    public record Entry(ItemStack stack, long count) {}

    private final Container slots2;
    private final @Nullable RetrievalBlockEntity retrieval;
    private final Player player;
    /**
     * Server: whether claims were live, and who owned the land under the block, when the screen was opened. If either
     * changes while it is open (a siege, a deed, the claim lapsing) the screen closes, so it can never go on serving
     * whoever owns the land next.
     */
    private final boolean openedLive;
    private final Optional<UUID> openedOwner;

    // Server: what was last sent. Client: what was last received.
    private List<Entry> entries = List.of();
    private int burn, burnTotal, range, chests;
    private int sinceRefresh = REFRESH_TICKS, sinceStatus;
    private boolean sent;

    public RetrievalMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(2), null);
    }

    public RetrievalMenu(int id, Inventory inventory, RetrievalBlockEntity retrieval) {
        this(id, inventory, retrieval, retrieval);
    }

    private RetrievalMenu(int id, Inventory inventory, Container container, @Nullable RetrievalBlockEntity retrieval) {
        super(Content.RETRIEVAL_MENU.get(), id);
        this.slots2 = container;
        this.retrieval = retrieval;
        this.player = inventory.player;
        boolean server = retrieval != null && retrieval.getLevel() instanceof ServerLevel;
        this.openedLive = server && Domain.applies(retrieval.getLevel());
        this.openedOwner = server ? Domain.owner(retrieval.getLevel(), retrieval.getBlockPos()) : Optional.empty();
        addSlot(new Slot(container, RetrievalBlockEntity.FUEL, FUEL_X, FUEL_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return RetrievalBlockEntity.isFuel(stack);
            }
        });
        addSlot(new Slot(container, RetrievalBlockEntity.CARD, CARD_X, CARD_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof RangeCardItem;
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
    }

    // ----- what the screen reads -----

    public List<Entry> entries() {
        return entries;
    }

    public int burn() {
        return burn;
    }

    public int burnTotal() {
        return burnTotal;
    }

    public int range() {
        return range;
    }

    public int chests() {
        return chests;
    }

    public boolean lit() {
        return burn > 0;
    }

    /** Client: the server's latest list. */
    public void receive(RetrievalPayloads.Contents contents) {
        entries = contents.entries();
        burn = contents.burn();
        burnTotal = contents.burnTotal();
        range = contents.range();
        chests = contents.chests();
    }

    /** Client: the fire burns down between the server's reports. */
    public void clientTick() {
        if (burn > 0) burn--;
    }

    // ----- server -----

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (retrieval == null || !(player instanceof ServerPlayer serverPlayer)) return;
        if (!stillTheirs(serverPlayer)) {
            // Before anything is listed: the next list would be the new owner's.
            serverPlayer.closeContainer();
            return;
        }
        sinceStatus++;
        if (++sinceRefresh < REFRESH_TICKS) return;
        sinceRefresh = 0;
        List<TinChestBlockEntity> inReach = retrieval.chests();
        List<WirelessIndex.Entry> remote = retrieval.remoteChests();
        List<Entry> now = snapshot(inReach, remote);
        int nowRange = retrieval.range();
        int count = inReach.size() + remote.size();
        boolean litChanged = (burn > 0) != retrieval.lit();
        if (sent && !litChanged && sinceStatus < STATUS_TICKS && nowRange == range && count == chests && same(now, entries)) return;
        entries = now;
        burn = retrieval.burn();
        burnTotal = retrieval.burnTotal();
        range = nowRange;
        chests = count;
        sinceStatus = 0;
        sent = true;
        if (serverPlayer.connection.hasChannel(RetrievalPayloads.Contents.TYPE))
            PacketDistributor.sendToPlayer(serverPlayer, new RetrievalPayloads.Contents(containerId, entries, burn, burnTotal, range, chests));
    }

    /** What the chests hold between them: the loaded ones as they are, the rest (Range Card IV) as last seen. */
    private static List<Entry> snapshot(List<TinChestBlockEntity> chests, List<WirelessIndex.Entry> remote) {
        Object2LongLinkedOpenCustomHashMap<ItemStack> totals = new Object2LongLinkedOpenCustomHashMap<>(ItemStackLinkedSet.TYPE_AND_TAG);
        for (TinChestBlockEntity chest : chests) {
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                ItemStack stack = chest.getItem(slot);
                if (!stack.isEmpty()) totals.addTo(stack, stack.getCount());
            }
        }
        for (WirelessIndex.Entry e : remote) for (ItemStack stack : e.items()) if (!stack.isEmpty()) totals.addTo(stack, stack.getCount());
        List<Entry> out = new ArrayList<>(totals.size());
        for (Object2LongMap.Entry<ItemStack> e : totals.object2LongEntrySet()) out.add(new Entry(e.getKey().copyWithCount(1), e.getLongValue()));
        return out;
    }

    private static boolean same(List<Entry> a, List<Entry> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++)
            if (a.get(i).count != b.get(i).count || !ItemStack.isSameItemSameComponents(a.get(i).stack, b.get(i).stack)) return false;
        return true;
    }

    /**
     * Server: a click on an item in the grid. A left click picks up a stack (or tops up the stack already held), a
     * right click picks up half a stack, and a shift click sends a stack straight to the player's inventory.
     */
    public void take(ServerPlayer player, ItemStack wanted, int mode) {
        if (retrieval == null || wanted.isEmpty() || !retrieval.lit() || player.isSpectator() || !stillValid(player)) return;
        if (!stillTheirs(player)) {
            player.closeContainer();
            return;
        }
        List<TinChestBlockEntity> inReach = new ArrayList<>(retrieval.chests());
        long available = 0;
        for (TinChestBlockEntity chest : inReach)
            for (int slot = 0; slot < chest.getContainerSize(); slot++)
                if (ItemStack.isSameItemSameComponents(chest.getItem(slot), wanted)) available += chest.getItem(slot).getCount();
        // Range Card IV: chests in unloaded chunks that held this when last seen, loaded briefly to take from.
        List<WirelessIndex.Entry> remote = retrieval.remoteChests();
        for (WirelessIndex.Entry e : remote) {
            boolean has = false;
            for (ItemStack stack : e.items()) if (ItemStack.isSameItemSameComponents(stack, wanted)) has = true;
            if (has) {
                TinChestBlockEntity chest = loadBriefly(player.level(), e.pos());
                if (chest != null && chest.wireless()) {
                    inReach.add(chest);
                    for (int slot = 0; slot < chest.getContainerSize(); slot++)
                        if (ItemStack.isSameItemSameComponents(chest.getItem(slot), wanted)) available += chest.getItem(slot).getCount();
                }
            }
        }
        if (available <= 0) return;
        int max = wanted.getMaxStackSize();
        ItemStack carried = getCarried();
        int want;
        if (mode == SHIFT) {
            want = Math.min(max, room(player.getInventory(), wanted));
        } else if (carried.isEmpty()) {
            want = mode == RIGHT ? (int) ((Math.min(available, max) + 1) / 2) : max;
        } else if (ItemStack.isSameItemSameComponents(carried, wanted)) {
            want = mode == RIGHT ? Math.min(1, max - carried.getCount()) : max - carried.getCount();
        } else {
            return;
        }
        if (want <= 0) return;

        ItemStack got = ItemStack.EMPTY;
        ServerLevel level = player.level();
        for (TinChestBlockEntity chest : inReach) {
            boolean touched = false;
            for (int slot = chest.getContainerSize() - 1; slot >= 0 && want > 0; slot--) {
                ItemStack stack = chest.getItem(slot);
                if (!ItemStack.isSameItemSameComponents(stack, wanted)) continue;
                ItemStack part = chest.removeItem(slot, Math.min(want, stack.getCount()));
                want -= part.getCount();
                if (got.isEmpty()) got = part;
                else got.grow(part.getCount());
                touched = true;
            }
            if (touched) {
                chest.setChanged();
                var at = chest.getBlockPos();
                level.sendParticles(new DustParticleOptions(SPARK, 0.8F), at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, 6, 0.25, 0.1, 0.25, 0.0);
            }
            if (want <= 0) break;
        }
        if (got.isEmpty()) return;
        if (mode == SHIFT) {
            player.getInventory().placeItemBackInInventory(got, Prediction.SERVER_ONLY);
        } else if (carried.isEmpty()) {
            setCarried(got);
        } else {
            carried.grow(got.getCount());
        }
        var at = retrieval.getBlockPos();
        level.playSound(null, at, Content.RETRIEVAL_TAKE.get(), SoundSource.BLOCKS, 0.5F, 0.95F + level.getRandom().nextFloat() * 0.15F);
        sinceRefresh = REFRESH_TICKS; // show the new totals on the next tick
        broadcastChanges();
    }

    /**
     * Loads the chunk of a chest for a moment, with a short ticket that runs out by itself (nothing stays loaded), and
     * returns the chest there; null if it's gone.
     */
    private static @Nullable TinChestBlockEntity loadBriefly(ServerLevel level, net.minecraft.core.BlockPos pos) {
        net.minecraft.world.level.ChunkPos chunk = net.minecraft.world.level.ChunkPos.containing(pos);
        level.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL, chunk, 1);
        level.getChunk(chunk.x(), chunk.z());
        if (level.getBlockEntity(pos) instanceof TinChestBlockEntity chest) return chest;
        WirelessIndex.of(level).forget(pos); // broken while away
        return null;
    }

    /** How many more of this item the player's main inventory can take. */
    private static int room(Inventory inventory, ItemStack stack) {
        int room = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack there = inventory.getItem(slot);
            if (there.isEmpty()) room += stack.getMaxStackSize();
            else if (ItemStack.isSameItemSameComponents(there, stack)) room += Math.max(0, there.getMaxStackSize() - there.getCount());
        }
        return room;
    }

    @Override
    public boolean stillValid(Player player) {
        return slots2.stillValid(player);
    }

    /**
     * Server: whether this player may still use the block the way they could when they opened it. The land under it
     * has the owner it had then, and Dominion (where it can be asked) still lets them use it, so a withdrawn treaty
     * counts too.
     */
    private boolean stillTheirs(ServerPlayer player) {
        if (retrieval == null || !(retrieval.getLevel() instanceof ServerLevel level)) return true;
        return Domain.applies(level) == openedLive && Domain.owner(level, retrieval.getBlockPos()).equals(openedOwner)
                && Domain.mayUse(level, retrieval.getBlockPos(), player);
    }

    /** Shift-clicking coal or a card in the inventory sends it to its slot; shift-clicking a slot empties it. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (index < 2) {
            if (!moveItemStackTo(stack, 2, slots.size(), true)) return ItemStack.EMPTY;
        } else if (RetrievalBlockEntity.isFuel(stack)) {
            if (!moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        } else if (stack.getItem() instanceof RangeCardItem) {
            if (!moveItemStackTo(stack, 1, 2, false)) return ItemStack.EMPTY;
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }
}
