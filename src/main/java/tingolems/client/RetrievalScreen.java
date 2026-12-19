package tingolems.client;

import com.mojang.blaze3d.platform.InputConstants;
import tingolems.TinGolems;
import tingolems.retrieval.RetrievalBlockEntity;
import tingolems.retrieval.RetrievalMenu;
import tingolems.retrieval.RetrievalPayloads;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

/**
 * The retrieval block's screen: a double-chest-sized window onto everything the wireless tin chests in reach hold,
 * stacked and sorted, with a scrollbar and a search box. Items can only be taken out.
 */
public class RetrievalScreen extends AbstractContainerScreen<RetrievalMenu> {
    private static final Identifier TEXTURE = TinGolems.id("textures/gui/container/retrieval.png");
    private static final Identifier BUTTON = Identifier.withDefaultNamespace("widget/button");
    private static final Identifier BUTTON_HIGHLIGHTED = Identifier.withDefaultNamespace("widget/button_highlighted");
    private static final Identifier SCROLLER = Identifier.withDefaultNamespace("container/creative_inventory/scroller");
    private static final Identifier SCROLLER_DISABLED = Identifier.withDefaultNamespace("container/creative_inventory/scroller_disabled");
    private static final Identifier FLAME = TinGolems.id("container/retrieval/flame");
    private static final Identifier EMPTY_FUEL = TinGolems.id("container/retrieval/empty_fuel");
    private static final Identifier EMPTY_CARD = TinGolems.id("container/retrieval/empty_card");
    private static final Identifier SORT_NAME = TinGolems.id("container/retrieval/sort_name");
    private static final Identifier SORT_COUNT = TinGolems.id("container/retrieval/sort_count");
    private static final int WIDTH = RetrievalMenu.TAB + 194, HEIGHT = 222;
    private static final int COLUMNS = RetrievalMenu.COLUMNS, ROWS = RetrievalMenu.ROWS, GRID_X = RetrievalMenu.GRID_X, GRID_Y = RetrievalMenu.GRID_Y;
    private static final int SCROLL_X = GRID_X + COLUMNS * 18 + 4, SCROLL_HEIGHT = ROWS * 18, SCROLLER_HEIGHT = 15;
    private static final int FLAME_X = 7, FLAME_Y = 46, SORT_X = 6, SORT_Y = 88, SEARCH_X = RetrievalMenu.TAB + 100, SEARCH_WIDTH = 84;
    private static final int TEXT = 0xFF404040;
    /** Kept for the session, so the list comes up the way the player last left it. */
    private static boolean sortByCount;

    private EditBox search;
    private List<RetrievalMenu.Entry> shown = List.of();
    private List<RetrievalMenu.Entry> source = List.of();
    private String filter = "";
    private boolean sortedByCount;
    private int row;
    private boolean scrolling;
    private int hovered = -1;

    public RetrievalScreen(RetrievalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
        this.titleLabelX = GRID_X;
        this.inventoryLabelX = RetrievalMenu.INVENTORY_X;
        this.inventoryLabelY = RetrievalMenu.INVENTORY_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        String old = search == null ? "" : search.getValue();
        search = new EditBox(font, leftPos + SEARCH_X + 3, topPos + 6, SEARCH_WIDTH - 6, 9, Component.translatable("gui.tingolems.retrieval.search"));
        search.setMaxLength(40);
        search.setBordered(false);
        search.setTextColor(-1);
        search.setValue(old);
        search.setHint(Component.translatable("gui.tingolems.retrieval.search").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY)); // as the recipe book's
        addWidget(search);
    }

    // ----- the list -----

    private void refresh() {
        String wanted = search.getValue().toLowerCase(Locale.ROOT).strip();
        if (source == menu.entries() && wanted.equals(filter) && sortedByCount == sortByCount) return;
        source = menu.entries();
        filter = wanted;
        sortedByCount = sortByCount;
        List<Named> named = new ArrayList<>(source.size());
        for (RetrievalMenu.Entry entry : source) {
            String name = entry.stack().getHoverName().getString();
            if (wanted.isEmpty() || name.toLowerCase(Locale.ROOT).contains(wanted)) named.add(new Named(entry, name));
        }
        Comparator<Named> byName = Comparator.comparing(Named::name, String.CASE_INSENSITIVE_ORDER);
        named.sort(sortByCount ? Comparator.comparingLong((Named n) -> -n.entry().count()).thenComparing(byName) : byName);
        shown = named.stream().map(Named::entry).toList();
        row = Mth.clamp(row, 0, maxRow());
    }

    private record Named(RetrievalMenu.Entry entry, String name) {}

    private int maxRow() {
        return Math.max(0, (shown.size() + COLUMNS - 1) / COLUMNS - ROWS);
    }

    private RetrievalMenu.@Nullable Entry entryAt(int cell) {
        int index = cell + row * COLUMNS;
        return cell >= 0 && index < shown.size() ? shown.get(index) : null;
    }

    private int cellAt(double mouseX, double mouseY) {
        double x = mouseX - leftPos - GRID_X + 1, y = mouseY - topPos - GRID_Y + 1;
        if (x < 0 || y < 0 || x >= COLUMNS * 18 || y >= ROWS * 18) return -1;
        return (int) (x / 18) + (int) (y / 18) * COLUMNS;
    }

    /** Large totals are shortened so they fit the corner of a slot: 1.2k, 34k, 5.6M. */
    static String shortCount(long count) {
        if (count < 1000) return Long.toString(count);
        if (count < 10_000) return (count / 100) / 10.0 + "k";
        if (count < 1_000_000) return count / 1000 + "k";
        if (count < 10_000_000) return (count / 100_000) / 10.0 + "M";
        return count / 1_000_000 + "M";
    }

    @Override
    protected void containerTick() {
        menu.clientTick();
    }

    // ----- drawing -----

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, 256, 256);
        if (!menu.getSlot(0).hasItem()) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, EMPTY_FUEL, leftPos + RetrievalMenu.FUEL_X, topPos + RetrievalMenu.FUEL_Y, 16, 16);
        if (!menu.getSlot(1).hasItem()) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, EMPTY_CARD, leftPos + RetrievalMenu.CARD_X, topPos + RetrievalMenu.CARD_Y, 16, 16);
        if (menu.lit() && menu.burnTotal() > 0) {
            int lit = Mth.clamp(Mth.ceil(14.0F * menu.burn() / menu.burnTotal()), 1, 14);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, FLAME, 14, 14, 0, 14 - lit, leftPos + FLAME_X, topPos + FLAME_Y + 14 - lit, 14, lit);
        }
        // The sort button is a vanilla button, lit while the pointer is on it.
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, onSortButton(mouseX - leftPos, mouseY - topPos) ? BUTTON_HIGHLIGHTED : BUTTON,
                leftPos + SORT_X - 1, topPos + SORT_Y - 1, 18, 18);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sortByCount ? SORT_COUNT : SORT_NAME, leftPos + SORT_X, topPos + SORT_Y, 16, 16);
        int travel = SCROLL_HEIGHT - SCROLLER_HEIGHT;
        int scrollerY = maxRow() == 0 ? 0 : Math.round(travel * (float) row / maxRow());
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, maxRow() > 0 ? SCROLLER : SCROLLER_DISABLED, leftPos + SCROLL_X, topPos + GRID_Y + scrollerY, 12, SCROLLER_HEIGHT);
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        refresh();
        super.extractContents(graphics, mouseX, mouseY, a);
        search.extractRenderState(graphics, mouseX, mouseY, a);
        hovered = cellAt(mouseX, mouseY);
        int x0 = leftPos + GRID_X, y0 = topPos + GRID_Y;
        for (int cell = 0; cell < COLUMNS * ROWS; cell++) {
            RetrievalMenu.Entry entry = entryAt(cell);
            if (entry == null) break;
            int x = x0 + cell % COLUMNS * 18, y = y0 + cell / COLUMNS * 18;
            if (cell == hovered) graphics.fill(x, y, x + 16, y + 16, 0x80FFFFFF);
            graphics.item(entry.stack(), x, y);
            graphics.itemDecorations(font, entry.stack(), x, y, "");
            count(graphics, shortCount(entry.count()), x, y);
        }
        if (shown.isEmpty()) {
            Component message = !menu.lit() ? Component.translatable("gui.tingolems.retrieval.no_fuel")
                    : menu.chests() == 0 ? Component.translatable("gui.tingolems.retrieval.no_chests")
                    : source.isEmpty() ? Component.translatable("gui.tingolems.retrieval.empty")
                    : Component.translatable("gui.tingolems.retrieval.no_match");
            int centre = x0 + COLUMNS * 9 - 1;
            var lines = font.split(message, COLUMNS * 18 - 24);
            int y = y0 + ROWS * 9 - lines.size() * 5;
            int half = lines.stream().mapToInt(font::width).max().orElse(0) / 2 + 5;
            graphics.fill(centre - half, y - 5, centre + half, y + lines.size() * 10 + 3, 0xD0181C22);
            for (var line : lines) {
                graphics.text(font, line, centre - font.width(line) / 2, y, 0xFFE0E0E0, true);
                y += 10;
            }
        }
    }

    /** The total in the slot's corner. Always at half size, so that 12 and 1.2k sit side by side without jarring. */
    private void count(GuiGraphicsExtractor graphics, String text, int x, int y) {
        if (text.equals("1")) return;
        float scale = 0.5F;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + 16.5F - font.width(text) * scale, y + 16.5F - 8 * scale);
        graphics.pose().scale(scale, scale);
        graphics.text(font, text, 0, 0, -1, true);
        graphics.pose().popMatrix();
    }

    /** How many chests are in reach and how far that is; with Range Card IV, the owner's whole domain. */
    private Component status() {
        boolean one = menu.chests() == 1;
        if (menu.range() == RetrievalBlockEntity.DOMAIN)
            return Component.translatable(one ? "gui.tingolems.retrieval.status.domain.one" : "gui.tingolems.retrieval.status.domain", menu.chests());
        return Component.translatable(one ? "gui.tingolems.retrieval.status.one" : "gui.tingolems.retrieval.status", menu.chests(), menu.range());
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractLabels(graphics, mouseX, mouseY);
        if (!menu.lit()) return;
        // The status shares its line with the word Inventory. In a language where the two would touch, it shrinks to the count.
        int right = GRID_X + COLUMNS * 18 - 1, room = right - (inventoryLabelX + font.width(playerInventoryTitle) + 6);
        Component status = status();
        if (font.width(status) > room) status = Component.translatable("gui.tingolems.retrieval.status.short", menu.chests());
        if (font.width(status) <= room) graphics.text(font, status, right - font.width(status), inventoryLabelY, TEXT, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!menu.getCarried().isEmpty()) {
            super.extractTooltip(graphics, mouseX, mouseY);
            return;
        }
        RetrievalMenu.Entry entry = entryAt(hovered);
        if (entry != null) {
            List<Component> lines = new ArrayList<>(getTooltipFromContainerItem(entry.stack()));
            lines.add(Component.translatable("gui.tingolems.retrieval.stored", NumberFormat.getIntegerInstance().format(entry.count())).withStyle(ChatFormatting.AQUA));
            graphics.setTooltipForNextFrame(font, lines, entry.stack().getTooltipImage(), entry.stack(), mouseX, mouseY);
        } else if (isHovering(FLAME_X, FLAME_Y, 14, 14, mouseX, mouseY)) {
            graphics.setComponentTooltipForNextFrame(font, List.of(fuelLine(),
                    Component.translatable("gui.tingolems.retrieval.fuel.hint").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        } else if (onSortButton(mouseX - leftPos, mouseY - topPos)) {
            graphics.setTooltipForNextFrame(font, Component.translatable(sortByCount ? "gui.tingolems.retrieval.sort.count" : "gui.tingolems.retrieval.sort.name"), mouseX, mouseY);
        } else if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index == 0) {
            graphics.setComponentTooltipForNextFrame(font, List.of(Component.translatable("gui.tingolems.retrieval.fuel_slot"),
                    Component.translatable("gui.tingolems.retrieval.fuel.hint").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        } else if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index == 1) {
            graphics.setComponentTooltipForNextFrame(font, List.of(Component.translatable("gui.tingolems.retrieval.card_slot"),
                    Component.translatable("gui.tingolems.retrieval.card_slot.hint", menu.range()).withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        } else {
            super.extractTooltip(graphics, mouseX, mouseY);
        }
    }

    private Component fuelLine() {
        if (!menu.lit()) return Component.translatable("gui.tingolems.retrieval.fuel.out").withStyle(ChatFormatting.RED);
        int minutes = menu.burn() / 1200;
        if (minutes >= 60) return Component.translatable("gui.tingolems.retrieval.fuel.hours", minutes / 60, minutes % 60);
        return Component.translatable("gui.tingolems.retrieval.fuel.minutes", Math.max(1, minutes));
    }

    // ----- input -----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - leftPos, y = event.y() - topPos;
        boolean onSearch = x >= SEARCH_X && x < SEARCH_X + SEARCH_WIDTH && y >= 4 && y < 16;
        if (onSearch && event.button() == InputConstants.MOUSE_BUTTON_RIGHT) search.setValue("");
        search.setFocused(onSearch);
        if (onSearch) {
            setFocused(search);
            return true;
        }
        setFocused(null);
        if (x >= SCROLL_X && x < SCROLL_X + 12 && y >= GRID_Y && y < GRID_Y + SCROLL_HEIGHT) {
            scrolling = maxRow() > 0;
            if (scrolling) dragScroller(event.y());
            return true;
        }
        if (onSortButton(x, y)) {
            sortByCount = !sortByCount;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
        }
        int cell = cellAt(event.x(), event.y());
        if (cell >= 0) {
            RetrievalMenu.Entry entry = entryAt(cell);
            boolean left = event.button() == InputConstants.MOUSE_BUTTON_LEFT, right = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
            if (entry != null && (left || right)) {
                ItemStack carried = menu.getCarried();
                if (carried.isEmpty() || ItemStack.isSameItemSameComponents(carried, entry.stack())) {
                    int mode = event.hasShiftDown() && carried.isEmpty() ? RetrievalMenu.SHIFT : right ? RetrievalMenu.RIGHT : RetrievalMenu.LEFT;
                    ClientPacketDistributor.sendToServer(new RetrievalPayloads.Take(menu.containerId, entry.stack(), mode));
                }
            }
            return true; // nothing is ever put in, and a click on the grid never drops the held stack
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Whether a point, counted from the screen's corner, is on the sort button. */
    private static boolean onSortButton(double x, double y) {
        return x >= SORT_X - 1 && x < SORT_X + 17 && y >= SORT_Y - 1 && y < SORT_Y + 17;
    }

    private void dragScroller(double mouseY) {
        float at = ((float) mouseY - topPos - GRID_Y - SCROLLER_HEIGHT / 2.0F) / (SCROLL_HEIGHT - SCROLLER_HEIGHT);
        row = Math.round(Mth.clamp(at, 0.0F, 1.0F) * maxRow());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrolling) {
            dragScroller(event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        scrolling = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (super.mouseScrolled(x, y, scrollX, scrollY)) return true;
        if (maxRow() == 0) return false;
        row = Mth.clamp(row - (int) Math.signum(scrollY), 0, maxRow());
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return search.isFocused() && search.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (search.isFocused()) {
            if (event.isEscape()) {
                search.setFocused(false);
                setFocused(null);
                return true;
            }
            search.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isInputCaptured() {
        return super.isInputCaptured() || search.isFocused();
    }
}
