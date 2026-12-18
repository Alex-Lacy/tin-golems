package io.github.alexlacy.tingolems.chest;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The label frame as a one-slot container, so the chest's menu can show it as a slot. It holds a single item. */
public final class LabelContainer implements Container {
    private final TinChestBlockEntity chest;

    public LabelContainer(TinChestBlockEntity chest) {
        this.chest = chest;
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return !chest.isLabeled();
    }

    @Override
    public ItemStack getItem(int slot) {
        return chest.label();
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return amount > 0 ? chest.takeLabel() : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return chest.takeLabel();
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (stack.isEmpty() && !chest.isLabeled()) return;
        chest.setLabel(stack);
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public void setChanged() {}

    @Override
    public boolean stillValid(Player player) {
        return chest.stillValid(player);
    }

    @Override
    public void clearContent() {
        chest.setLabel(ItemStack.EMPTY);
    }
}
