package io.github.alexlacy.tingolems.chest;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A tin chest's menu: twelve columns of storage (three rows, or six for a pair) and the label frame in a tab at the side. */
public class TinChestMenu extends AbstractContainerMenu {
    public static final int COLUMNS = 12, SINGLE_ROWS = 3, DOUBLE_ROWS = 6;
    /** Where things sit, for the menu and the screen alike. */
    public static final int GRID_X = 8, GRID_Y = 18, WIDTH = 230, INVENTORY_X = 35, LABEL_X = 238, LABEL_Y = 24;

    private final Container container;
    private final int rows;

    public TinChestMenu(MenuType<?> type, int id, Inventory inventory, int rows) {
        this(type, id, inventory, new SimpleContainer(rows * COLUMNS), new SimpleContainer(1), rows);
    }

    public TinChestMenu(MenuType<?> type, int id, Inventory inventory, Container container, Container label, int rows) {
        super(type, id);
        checkContainerSize(container, rows * COLUMNS);
        this.container = container;
        this.rows = rows;
        container.startOpen(inventory.player);
        for (int row = 0; row < rows; row++)
            for (int col = 0; col < COLUMNS; col++) addSlot(new Slot(container, col + row * COLUMNS, GRID_X + col * 18, GRID_Y + row * 18));
        addSlot(new Slot(label, 0, LABEL_X, LABEL_Y) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        addStandardInventorySlots(inventory, INVENTORY_X, inventoryY(rows));
    }

    public static int inventoryY(int rows) {
        return GRID_Y + rows * 18 + 13;
    }

    public Container container() {
        return container;
    }

    public int rows() {
        return rows;
    }

    public int labelSlot() {
        return rows * COLUMNS;
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        int storage = rows * COLUMNS, firstInventory = storage + 1;
        if (index == storage) {
            // The label comes out into the player's inventory; nothing is ever shift-clicked into the frame.
            ItemStack label = slot.remove(1);
            if (!moveItemStackTo(label, firstInventory, slots.size(), true)) {
                slot.set(label);
                return ItemStack.EMPTY;
            }
            return ItemStack.EMPTY;
        }
        if (index < storage) {
            if (!moveItemStackTo(stack, firstInventory, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, storage, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }
}
