package io.github.alexlacy.tingolems.retrieval;

import io.github.alexlacy.tingolems.Config;
import io.github.alexlacy.tingolems.Content;
import io.github.alexlacy.tingolems.chest.ChestIndex;
import io.github.alexlacy.tingolems.chest.TinChestBlockEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * A retrieval block's fuel, card and fire. It keeps no list of chests: when a menu is open it asks the
 * {@link ChestIndex} for the wireless tin chests in reach.
 */
public class RetrievalBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    public static final int FUEL = 0, CARD = 1;
    private static final int[] FUEL_ONLY = {FUEL};

    private NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
    /** Ticks the piece of fuel now burning still has, and how many it started with. */
    private int burn, burnTotal;

    public RetrievalBlockEntity(BlockPos pos, BlockState state) {
        super(Content.RETRIEVAL_BE.get(), pos, state);
    }

    /** How long one piece of fuel burns, in ticks; 0 for anything that is not coal or a coal block. */
    public static int fuelTicks(ItemStack stack) {
        int coal = Config.COAL_MINUTES.get() * 1200;
        if (stack.is(Items.COAL)) return coal;
        if (stack.is(Items.COAL_BLOCK)) return coal * 10;
        return 0;
    }

    public static boolean isFuel(ItemStack stack) {
        return stack.is(Items.COAL) || stack.is(Items.COAL_BLOCK);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RetrievalBlockEntity be) {
        if (be.burn > 0) be.burn--;
        if (be.burn <= 0) {
            ItemStack fuel = be.items.get(FUEL);
            int ticks = fuelTicks(fuel);
            if (ticks > 0) {
                fuel.shrink(1);
                be.burn = be.burnTotal = ticks;
                be.setChanged();
            }
        }
        boolean lit = be.burn > 0;
        if (lit != state.getValue(RetrievalBlock.LIT)) {
            level.setBlock(pos, state.setValue(RetrievalBlock.LIT, lit), 3);
            level.playSound(null, pos, lit ? Content.RETRIEVAL_ON.get() : Content.RETRIEVAL_OFF.get(), net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, 1.0F);
            be.setChanged();
        } else if (lit && level.getGameTime() % 1200 == 0) {
            be.setChanged(); // so a long burn is not lost if the chunk is never otherwise saved
        }
    }

    public boolean lit() {
        return burn > 0;
    }

    public int burn() {
        return burn;
    }

    public int burnTotal() {
        return burnTotal;
    }

    /** How far the block reaches to each side, from the card in its slot. */
    public int range() {
        return Config.range(RangeCardItem.tierOf(items.get(CARD)));
    }

    /** The wireless tin chests in reach, nearest first. Empty while the block is out of fuel. */
    public List<TinChestBlockEntity> chests() {
        if (!(level instanceof ServerLevel server) || !lit()) return List.of();
        int range = range();
        List<TinChestBlockEntity> out = new ArrayList<>();
        for (TinChestBlockEntity chest : ChestIndex.of(server).inBox(worldPosition, range, range)) if (chest.wireless()) out.add(chest);
        out.sort(Comparator.comparingDouble(c -> c.getBlockPos().distSqr(worldPosition)));
        return out;
    }

    // ----- container -----

    @Override
    public int getContainerSize() {
        return 2;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == FUEL ? isFuel(stack) : stack.getItem() instanceof RangeCardItem;
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return FUEL_ONLY;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return slot == FUEL && isFuel(stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return false;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.tingolems.retrieval");
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new RetrievalMenu(id, inventory, this);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(2, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        burn = input.getIntOr("burn", 0);
        burnTotal = input.getIntOr("burn_total", 0);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("burn", burn);
        output.putInt("burn_total", burnTotal);
    }
}
