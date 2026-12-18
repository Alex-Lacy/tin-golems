package io.github.alexlacy.tingolems.client;

import io.github.alexlacy.tingolems.TinGolems;
import io.github.alexlacy.tingolems.chest.TinChestMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** A tin chest's screen: the wide storage grid, and the label frame in a tab on the right. */
public class TinChestScreen extends AbstractContainerScreen<TinChestMenu> {
    private static final Identifier SINGLE = TinGolems.id("textures/gui/container/tin_chest.png");
    private static final Identifier DOUBLE = TinGolems.id("textures/gui/container/tin_chest_double.png");
    private static final Identifier EMPTY_LABEL = TinGolems.id("container/tin_chest/empty_label");
    /** How far the label tab sticks out past the panel's right edge, and where it sits. */
    private static final int TAB_WIDTH = 30, TAB_TOP = 14, TAB_HEIGHT = 38;

    public TinChestScreen(TinChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, TinChestMenu.WIDTH, TinChestMenu.inventoryY(menu.rows()) + 83);
        this.inventoryLabelX = TinChestMenu.INVENTORY_X;
        this.inventoryLabelY = TinChestMenu.inventoryY(menu.rows()) - 11;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        Identifier texture = menu.rows() == TinChestMenu.DOUBLE_ROWS ? DOUBLE : SINGLE;
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, leftPos, topPos, 0.0F, 0.0F, imageWidth + TAB_WIDTH, imageHeight, 512, 256);
        if (!menu.getSlot(menu.labelSlot()).hasItem())
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, EMPTY_LABEL, leftPos + TinChestMenu.LABEL_X, topPos + TinChestMenu.LABEL_Y, 16, 16);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (hoveredSlot != null && hoveredSlot.index == menu.labelSlot() && menu.getCarried().isEmpty()) {
            if (!hoveredSlot.hasItem()) {
                graphics.setComponentTooltipForNextFrame(font, List.of(
                        Component.translatable("gui.tingolems.label.empty"),
                        Component.translatable("gui.tingolems.label.empty.hint").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            } else {
                graphics.setComponentTooltipForNextFrame(font, List.of(
                        Component.translatable("gui.tingolems.label.set", hoveredSlot.getItem().getItemName()),
                        Component.translatable("gui.tingolems.label.set.hint").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            }
            return;
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    /** The tab counts as part of the screen, so a click on it never throws the held item away. */
    @Override
    protected boolean hasClickedOutside(double mx, double my, int xo, int yo) {
        boolean onTab = mx >= xo + imageWidth && mx < xo + imageWidth + TAB_WIDTH && my >= yo + TAB_TOP && my < yo + TAB_TOP + TAB_HEIGHT;
        return !onTab && super.hasClickedOutside(mx, my, xo, yo);
    }
}
