package tingolems.chest;

import tingolems.Content;
import tingolems.mixin.CompoundContainerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * A tin chest's storage and its label. A single chest keeps its own label; a pair has one label between them, kept in
 * whichever half holds it, and when that half is broken the label moves to the half that is left.
 */
public class TinChestBlockEntity extends ChestBlockEntity {
    public static final int SLOTS = 36;

    private ItemStack label = ItemStack.EMPTY;

    public TinChestBlockEntity(BlockPos pos, BlockState state) {
        super(Content.TIN_CHEST_BE.get(), pos, state);
        setItems(NonNullList.withSize(SLOTS, ItemStack.EMPTY));
    }

    @Override
    public int getContainerSize() {
        return SLOTS;
    }

    public boolean wireless() {
        return getBlockState().getBlock() instanceof TinChestBlock block && block.wireless();
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable(wireless() ? "container.tingolems.wireless_tin_chest" : "container.tingolems.tin_chest");
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new TinChestMenu(Content.TIN_CHEST_MENU.get(), id, inventory, this, TinChestMenu.SINGLE_ROWS);
    }

    // ----- label -----

    /** The other half of a pair, if this chest is one of a pair and the other half is loaded. */
    public @Nullable TinChestBlockEntity partner() {
        if (level == null) return null;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof TinChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        BlockPos other = ChestBlock.getConnectedBlockPos(worldPosition, state);
        return level.isLoaded(other) && level.getBlockEntity(other) instanceof TinChestBlockEntity chest ? chest : null;
    }

    /** The tin chest behind a storage, whether that is one chest or the two halves of a pair together. Null for anything else. */
    public static @Nullable TinChestBlockEntity of(Container storage) {
        if (storage instanceof TinChestBlockEntity chest) return chest;
        return storage instanceof CompoundContainer && ((CompoundContainerAccessor) storage).tingolems$first() instanceof TinChestBlockEntity chest ? chest : null;
    }

    /** What this chest is labeled for: its own label, or its other half's. Empty for a drop-off chest. */
    public ItemStack label() {
        if (!label.isEmpty()) return label;
        TinChestBlockEntity partner = partner();
        return partner == null ? ItemStack.EMPTY : partner.label;
    }

    public boolean isLabeled() {
        return !label().isEmpty();
    }

    /** Whether this chest is labeled for this kind of item. Only the kind counts, not its enchantments or damage. */
    public boolean accepts(ItemStack stack) {
        ItemStack label = label();
        return !label.isEmpty() && ItemStack.isSameItem(label, stack);
    }

    /** Labels the chest (and its other half with it). An empty stack clears the label. */
    public void setLabel(ItemStack stack) {
        boolean had = isLabeled();
        TinChestBlockEntity partner = partner();
        if (partner != null && !partner.label.isEmpty()) partner.store(ItemStack.EMPTY);
        store(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        if (level != null && !level.isClientSide()) {
            SoundEvent sound = stack.isEmpty() ? (had ? Content.LABEL_REMOVE.get() : null) : Content.LABEL_SET.get();
            if (sound != null) level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
    }

    /** Takes the label out and hands it back. */
    public ItemStack takeLabel() {
        ItemStack old = label().copy();
        if (!old.isEmpty()) setLabel(ItemStack.EMPTY);
        return old;
    }

    private void store(ItemStack stack) {
        label = stack;
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** This chest's own label, for the renderer: only the half that holds a pair's label draws it. */
    public ItemStack ownLabel() {
        return label;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel server) WirelessIndex.of(server).forget(pos);
        if (!label.isEmpty() && level != null) {
            // A pair's label stays with the half that is left; a single chest drops it.
            TinChestBlockEntity other = null;
            if (state.getBlock() instanceof TinChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                    && level.getBlockEntity(ChestBlock.getConnectedBlockPos(pos, state)) instanceof TinChestBlockEntity chest) other = chest;
            if (other != null && other.label.isEmpty()) other.store(label);
            else Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), label);
            label = ItemStack.EMPTY;
        }
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        label = input.read("label", ItemStack.CODEC).orElse(ItemStack.EMPTY);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!label.isEmpty()) output.store("label", ItemStack.CODEC, label);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Clients only need the label, to draw it in the frame. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (!label.isEmpty()) tag.store("label", ItemStack.CODEC, registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), label);
        return tag;
    }

    // ----- the index -----

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            ChestIndex.of(server).add(this);
            if (wireless()) WirelessIndex.of(server).record(this);
        }
    }

    /** A wireless chest's contents are remembered as its chunk unloads, for Range Card IV (see {@link WirelessIndex}). */
    @Override
    public void onChunkUnloaded() {
        if (level instanceof ServerLevel server && wireless()) WirelessIndex.of(server).record(this);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel server) ChestIndex.of(server).remove(this);
        super.setRemoved();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level instanceof ServerLevel server) ChestIndex.of(server).add(this);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level instanceof ServerLevel server) {
            ChestIndex.of(server).bump();
            if (wireless()) WirelessIndex.of(server).touch(this);
        }
    }
}
