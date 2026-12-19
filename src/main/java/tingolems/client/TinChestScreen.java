package tingolems.client;

import tingolems.TinGolems;
import tingolems.chest.TinChestMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** A tin chest's screen: twelve slots wide, three rows for one chest and six for a pair. */
public class TinChestScreen extends AbstractContainerScreen<TinChestMenu> {
    private static final Identifier SINGLE = TinGolems.id("textures/gui/container/tin_chest.png");
    private static final Identifier DOUBLE = TinGolems.id("textures/gui/container/tin_chest_double.png");

    public TinChestScreen(TinChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, TinChestMenu.WIDTH, TinChestMenu.inventoryY(menu.rows()) + 83);
        this.inventoryLabelX = TinChestMenu.INVENTORY_X;
        this.inventoryLabelY = TinChestMenu.inventoryY(menu.rows()) - 11;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        Identifier texture = menu.rows() == TinChestMenu.DOUBLE_ROWS ? DOUBLE : SINGLE;
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, 512, 256);
    }
}
