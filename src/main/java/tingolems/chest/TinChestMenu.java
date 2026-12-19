package tingolems.chest;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import tingolems.mixin.SlotAccessor;

/**
 * A tin chest's menu: twelve columns of storage, three rows for one chest and six for a pair.
 *
 * <p>It is a vanilla {@link ChestMenu}, so everything that works on chest menus (sorting and transfer mods, the
 * chest's own count of who has it open) works on it. Vanilla lays chests out nine to a row, so the menu tells vanilla
 * the number of nine-slot rows that holds the same slots (4 or 8, which is what {@link #getRowCount()} answers and
 * what keeps "rows times nine" right for anyone who counts that way), then moves the slots to where the wider screen
 * shows them.
 */
public class TinChestMenu extends ChestMenu {
    public static final int COLUMNS = 12, SINGLE_ROWS = 3, DOUBLE_ROWS = 6;
    /** Where things sit, for the menu and the screen alike. */
    public static final int GRID_X = 8, GRID_Y = 18, WIDTH = 230, INVENTORY_X = 35;
    /** Under the chest's rows the window is only as wide as the inventory: where that part starts and how wide it is. */
    public static final int STEM_X = INVENTORY_X - 8, STEM_WIDTH = 176;
    private static final int VANILLA_COLUMNS = 9, VANILLA_X = 8;

    private final int rows;

    public TinChestMenu(MenuType<?> type, int id, Inventory inventory, int rows) {
        this(type, id, inventory, new SimpleContainer(rows * COLUMNS), rows);
    }

    public TinChestMenu(MenuType<?> type, int id, Inventory inventory, Container container, int rows) {
        super(type, id, inventory, container, rows * COLUMNS / VANILLA_COLUMNS);
        this.rows = rows;
        int storage = rows * COLUMNS, raised = (getRowCount() - rows) * 18;
        for (int index = 0; index < slots.size(); index++) {
            Slot slot = slots.get(index);
            SlotAccessor place = (SlotAccessor) slot;
            if (index < storage) {
                place.tingolems$setX(GRID_X + index % COLUMNS * 18);
                place.tingolems$setY(GRID_Y + index / COLUMNS * 18);
            } else {
                place.tingolems$setX(slot.x - VANILLA_X + INVENTORY_X);
                place.tingolems$setY(slot.y - raised);
            }
        }
    }

    public static int inventoryY(int rows) {
        return GRID_Y + rows * 18 + 13;
    }

    /** The first row of the window's narrow part, just under the chest's rows. */
    public static int stepY(int rows) {
        return inventoryY(rows) - 7;
    }

    /** The rows the screen shows, twelve slots each. */
    public int rows() {
        return rows;
    }
}
