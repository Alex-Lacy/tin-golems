package tingolems.client;

import tingolems.TinGolems;
import tingolems.chest.TinChestMenu;
import tingolems.mixin.client.AbstractContainerScreenAccessor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;

/**
 * A tin chest's screen: twelve slots wide, three rows for one chest and six for a pair. It is a vanilla chest screen
 * with its own size and background, so that mods which add to chest screens add to this one too. Under the chest's
 * rows the window steps in to the width of the player's inventory, so there is no bare panel either side of it.
 */
public class TinChestScreen extends ContainerScreen {
    private static final Identifier SINGLE = TinGolems.id("textures/gui/container/tin_chest.png");
    private static final Identifier DOUBLE = TinGolems.id("textures/gui/container/tin_chest_double.png");

    private final int rows;

    public TinChestScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.rows = ((TinChestMenu) menu).rows();
        AbstractContainerScreenAccessor size = (AbstractContainerScreenAccessor) this;
        size.tingolems$setImageWidth(TinChestMenu.WIDTH);
        size.tingolems$setImageHeight(TinChestMenu.inventoryY(rows) + 83);
        this.inventoryLabelX = TinChestMenu.INVENTORY_X;
        this.inventoryLabelY = TinChestMenu.inventoryY(rows) - 11;
    }

    /** The window is cut away either side of the inventory, and a click there is a click outside it. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        if (super.hasClickedOutside(mouseX, mouseY, left, top)) return true;
        double x = mouseX - left, y = mouseY - top;
        return y >= TinChestMenu.stepY(rows) && (x < TinChestMenu.STEM_X || x >= TinChestMenu.STEM_X + TinChestMenu.STEM_WIDTH);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a); // without vanilla's chest background, see ContainerScreenMixin
        Identifier texture = rows == TinChestMenu.DOUBLE_ROWS ? DOUBLE : SINGLE;
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, 512, 256);
    }
}
