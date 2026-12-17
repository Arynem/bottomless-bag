package com.bottomlessbag.client;

import com.bottomlessbag.BagNetwork;
import com.bottomlessbag.BagNetwork.Kind;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * Full-screen dark overlay: character on the left, a 5-wide scrolling item grid in the middle, details on the right.
 * Everything is laid out on a fixed 480x270 canvas that is fitted to the window, so GUI Scale has no effect.
 */
public class BagScreen extends Screen {
    private static final int W = 480, H = 270;
    private static final int COLS = 5, ROWS = 6, CELL = 30;
    private static final int GRID_X = 154, GRID_Y = 48;
    private static final int LEFT_X = 8, LEFT_W = 134;
    private static final int INFO_X = 318, INFO_W = 154;
    private static final int PANEL_BOTTOM = GRID_Y + ROWS * CELL - 2;
    private static final int TAB = 22, TAB_Y = 18, MAX_TABS = 17;
    private static final int SLOT = 22;
    private static final int HOTBAR_X = (W - 9 * SLOT) / 2, HOTBAR_Y = 244;
    private static final int WORN_X = LEFT_X + (LEFT_W - 5 * SLOT) / 2, WORN_Y = PANEL_BOTTOM - SLOT - 4;
    private static final int CRAFT_X = W - 68, CRAFT_Y = 4, CRAFT_W = 60, CRAFT_H = 13;
    private static final int ACCENT = 0xFFE8C872;
    private static final int TEXT = 0xFFEDEDED;
    private static final int MUTED = 0xFF9A9A9A;
    private static final EquipmentSlot[] WORN = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    static int selectedTab;

    private List<Categories.Category> categories;
    private int scrollRow;
    private Hold hold;
    private ItemStack focused = ItemStack.EMPTY;
    private long focusedCount;
    /** Canvas-to-screen transform. */
    private float scale, offsetX, offsetY;

    public BagScreen() {
        super(Component.translatable("bottomlessbag.title"));
    }

    @Override
    protected void init() {
        categories = Categories.build(minecraft);
        selectedTab = Math.clamp(selectedTab, 0, categories.size() - 1);
        var window = minecraft.getWindow();
        float pixels = Math.min(window.getWidth() / (float) W, window.getHeight() / (float) H);
        if (pixels >= 1) pixels = Mth.floor(pixels * 2) / 2F; // half steps keep the pixel art even
        scale = pixels / (float) window.getGuiScale();
        offsetX = (width - W * scale) / 2;
        offsetY = (height - H * scale) / 2;
    }

    private int screenX(int x) { return Math.round(offsetX + x * scale); }
    private int screenY(int y) { return Math.round(offsetY + y * scale); }
    private double canvasX(double x) { return (x - offsetX) / scale; }
    private double canvasY(double y) { return (y - offsetY) / scale; }

    private int firstTab() {
        return Math.clamp(selectedTab - MAX_TABS / 2, 0, Math.max(0, categories.size() - MAX_TABS));
    }
    private int tabX(int i) {
        return (W - Math.min(MAX_TABS, categories.size()) * TAB) / 2 + (i - firstTab()) * TAB;
    }

    private List<BagNetwork.Line> shown() {
        return filtered(categories.get(selectedTab));
    }

    static List<BagNetwork.Line> filtered(Categories.Category category) {
        var lines = ClientBag.lines().stream().filter(category.matches());
        if (category.newestFirst()) {
            lines = lines.sorted(Comparator.comparingLong(BagNetwork.Line::added).reversed()).limit(COLS * ROWS);
        }
        return lines.toList();
    }

    private static int maxScroll(int items) {
        return Math.max(0, Mth.positiveCeilDiv(items, COLS) - ROWS);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    /** The bag entry under a canvas position, or null. */
    private BagNetwork.Line lineAt(double mx, double my) {
        List<BagNetwork.Line> lines = shown();
        for (int n = 0; n < COLS * ROWS; n++) {
            int i = scrollRow * COLS + n;
            if (i >= lines.size()) break;
            if (inside(mx, my, GRID_X + n % COLS * CELL, GRID_Y + n / COLS * CELL, CELL - 2, CELL - 2)) {
                return lines.get(i);
            }
        }
        return null;
    }

    /** Hotbar (0-8) or worn slot (9-13) under a canvas position, or -1. */
    private int slotAt(double mx, double my) {
        for (int i = 0; i < 9 + WORN.length; i++) {
            if (inside(mx, my, slotX(i), slotY(i), SLOT - 2, SLOT - 2)) return i;
        }
        return -1;
    }

    private static int slotX(int i) { return i < 9 ? HOTBAR_X + i * SLOT : WORN_X + (i - 9) * SLOT; }
    private static int slotY(int i) { return i < 9 ? HOTBAR_Y : WORN_Y; }

    private ItemStack stackIn(int i) {
        return i < 9 ? minecraft.player.getInventory().getItem(i) : minecraft.player.getItemBySlot(WORN[i - 9]);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fillGradient(0, 0, width, height, 0xC8080A0E, 0xE6080A0E);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY();
        if (hold != null) hold.update(mouseX, mouseY);
        super.extractRenderState(g);
        double mx = canvasX(mouseX), my = canvasY(mouseY);

        g.pose().pushMatrix();
        g.pose().translate(offsetX, offsetY);
        g.pose().scale(scale, scale);
        drawTabs(g, mx, my);
        drawGrid(g, mx, my);
        drawSlots(g, mx, my);
        drawDetails(g);
        g.pose().popMatrix();

        // Drawn in screen coordinates: it clips itself with a scissor, which ignores the transform above.
        EntityPortraitWidget.extractEntityInInventoryFollowsMouse(g,
                screenX(LEFT_X), screenY(GRID_Y), screenX(LEFT_X + LEFT_W), screenY(WORN_Y - 4),
                56 * scale, 0.0625F, minecraft.player);

        ItemStack carried = carried();
        if (!carried.isEmpty()) {
            g.nextStratum(); // over everything else
            g.pose().pushMatrix();
            g.pose().translate(mouseX, mouseY);
            g.pose().scale(scale * 1.5F, scale * 1.5F);
            g.item(carried, -8, -8);
            g.itemDecorations(font, carried, -8, -8);
            g.pose().popMatrix();
        }
    }

    private void drawCell(GuiGraphicsExtractor g, int x, int y, int size, boolean highlight) {
        g.fill(x, y, x + size, y + size, highlight ? 0x50FFFFFF : 0x28FFFFFF);
        if (highlight) g.outline(x, y, size, size, ACCENT);
    }

    private void drawPanelBox(GuiGraphicsExtractor g, int x, int w) {
        g.fill(x, GRID_Y, x + w, PANEL_BOTTOM, 0x66000000);
        g.outline(x, GRID_Y, w, PANEL_BOTTOM - GRID_Y, 0x40FFFFFF);
    }

    private void drawTabs(GuiGraphicsExtractor g, double mx, double my) {
        g.centeredText(font, categories.get(selectedTab).name(), W / 2, 6, ACCENT);
        for (int i = firstTab(); i < Math.min(categories.size(), firstTab() + MAX_TABS); i++) {
            drawCell(g, tabX(i), TAB_Y, TAB - 2, i == selectedTab || inside(mx, my, tabX(i), TAB_Y, TAB - 2, TAB - 2));
            g.item(categories.get(i).icon(), tabX(i) + 2, TAB_Y + 2);
        }
        boolean craft = inside(mx, my, CRAFT_X, CRAFT_Y, CRAFT_W, CRAFT_H);
        g.fill(CRAFT_X, CRAFT_Y, CRAFT_X + CRAFT_W, CRAFT_Y + CRAFT_H, craft ? 0x50FFFFFF : 0x28FFFFFF);
    }

    private void drawGrid(GuiGraphicsExtractor g, double mx, double my) {
        List<BagNetwork.Line> lines = shown();
        scrollRow = Math.clamp(scrollRow, 0, maxScroll(lines.size()));
        BagNetwork.Line hovered = lineAt(mx, my);
        if (hovered != null) {
            focused = hovered.item();
            focusedCount = hovered.count();
        }
        for (int n = 0; n < COLS * ROWS; n++) {
            int i = scrollRow * COLS + n;
            int x = GRID_X + n % COLS * CELL;
            int y = GRID_Y + n / COLS * CELL;
            BagNetwork.Line line = i < lines.size() ? lines.get(i) : null;
            drawCell(g, x, y, CELL - 2, line != null && line == hovered);
            if (line == null) continue;
            g.pose().pushMatrix();
            g.pose().translate(x + 2, y + 2);
            g.pose().scale(1.5F, 1.5F);
            g.item(line.item(), 0, 0);
            g.itemDecorations(font, line.item(), 0, 0, line.count() > 1 ? shortCount(line.count()) : null);
            g.pose().popMatrix();
            if (line.favorite()) {
                g.nextStratum(); // above the item
                g.text(font, "\u2605", x + 1, y + 1, ACCENT);
            }
        }
        int max = maxScroll(lines.size());
        if (max > 0) {
            int track = ROWS * CELL - 2, x = GRID_X + COLS * CELL + 1;
            int thumb = Math.max(12, track * ROWS / (ROWS + max));
            int y = GRID_Y + (track - thumb) * scrollRow / max;
            g.fill(x, GRID_Y, x + 3, GRID_Y + track, 0x28FFFFFF);
            g.fill(x, y, x + 3, y + thumb, ACCENT);
        }
    }

    static String shortCount(long count) {
        if (count < 1_000) return Long.toString(count);
        if (count < 1_000_000) return count / 1_000 + "k";
        return count / 1_000_000 + "M";
    }

    private void drawSlots(GuiGraphicsExtractor g, double mx, double my) {
        drawPanelBox(g, LEFT_X, LEFT_W);
        g.centeredText(font, Component.translatable("bottomlessbag.hint"), W / 2, HOTBAR_Y - 12, MUTED);
        int over = slotAt(mx, my);
        for (int i = 0; i < 9 + WORN.length; i++) {
            ItemStack stack = stackIn(i);
            drawCell(g, slotX(i), slotY(i), SLOT - 2, i == over || i == minecraft.player.getInventory().getSelectedSlot());
            g.item(stack, slotX(i) + 2, slotY(i) + 2);
            g.itemDecorations(font, stack, slotX(i) + 2, slotY(i) + 2);
            if (i == over && !stack.isEmpty()) {
                focused = stack;
                focusedCount = stack.getCount();
            }
        }
    }

    private void drawDetails(GuiGraphicsExtractor g) {
        drawPanelBox(g, INFO_X, INFO_W);
        g.centeredText(font, Component.translatable("bottomlessbag.crafting"),
                CRAFT_X + CRAFT_W / 2, CRAFT_Y + 3, TEXT);
        if (focused.isEmpty()) return;

        g.pose().pushMatrix();
        g.pose().translate(INFO_X + INFO_W / 2F - 24, GRID_Y + 8);
        g.pose().scale(3, 3);
        g.item(focused, 0, 0);
        g.pose().popMatrix();

        int y = GRID_Y + 64;
        g.enableScissor(INFO_X, y, INFO_X + INFO_W, PANEL_BOTTOM - 14);
        for (Component text : Screen.getTooltipFromItem(minecraft, focused)) {
            for (FormattedCharSequence part : font.split(text, INFO_W - 12)) {
                g.text(font, part, INFO_X + 6, y, TEXT);
                y += 10;
            }
        }
        g.disableScissor();
        g.text(font, Component.translatable("bottomlessbag.held", focusedCount),
                INFO_X + 6, PANEL_BOTTOM - 12, ACCENT);
    }

    private void send(Kind kind, int slot, ItemStack item) {
        ClientPacketDistributor.sendToServer(new BagNetwork.Action(kind, slot, item));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        double mx = canvasX(mouseX), my = canvasY(mouseY);
        if (inside(mx, my, CRAFT_X, CRAFT_Y, CRAFT_W, CRAFT_H)) {
            openCrafting();
            return true;
        }
        for (int i = firstTab(); i < Math.min(categories.size(), firstTab() + MAX_TABS); i++) {
            if (inside(mx, my, tabX(i), TAB_Y, TAB - 2, TAB - 2)) {
                selectedTab = i;
                scrollRow = 0;
                return true;
            }
        }
        int slot = slotAt(mx, my);
        if (!carried().isEmpty()) {
            if (slot >= 0) clickSlot(slot, button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT ? 1 : 0);
            else if (overGrid(mx, my)) send(Kind.STORE_CARRIED, 0, ItemStack.EMPTY);
            return true;
        }
        BagNetwork.Line line = lineAt(mx, my);
        if (line != null) {
            ItemStack item = line.item();
            if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) send(Kind.FAVORITE, 0, item);
            else if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
                var target = minecraft.player.getEquipmentSlotForItem(item);
                Kind quick = target != EquipmentSlot.MAINHAND ? Kind.WEAR : Kind.QUICK_HOTBAR;
                hold = new Hold(cellAt(mx, my), mouseX, mouseY,
                        () -> send(quick, 0, item), () -> send(Kind.PICKUP, 0, item));
            }
            return true;
        }
        if (slot >= 0) {
            if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && !stackIn(slot).isEmpty()) {
                hold = new Hold("slot" + slot, mouseX, mouseY, () -> {
                    if (slot < 9) send(Kind.STORE_HOTBAR, slot, ItemStack.EMPTY);
                    else send(Kind.TAKE_OFF, WORN[slot - 9].ordinal(), ItemStack.EMPTY);
                }, () -> clickSlot(slot, 0));
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double mouseX = event.x(), mouseY = event.y();
        if (hold == null || event.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return super.mouseReleased(event);
        Hold ended = hold;
        hold = null;
        if (!ended.release()) return true;
        double mx = canvasX(mouseX), my = canvasY(mouseY);
        int slot = slotAt(mx, my);
        if (slot >= 0) {
            if (!ended.startedOn("slot" + slot)) clickSlot(slot, 0);
        } else if (overGrid(mx, my) && !ended.startedOn(cellAt(mx, my))) {
            send(Kind.STORE_CARRIED, 0, ItemStack.EMPTY);
        }
        return true; // released anywhere else: keep it on the cursor
    }

    private ItemStack carried() {
        return minecraft.player.inventoryMenu.getCarried();
    }

    private static boolean overGrid(double mx, double my) {
        return inside(mx, my, GRID_X, GRID_Y, COLS * CELL, ROWS * CELL);
    }

    private static int cellAt(double mx, double my) {
        if (!overGrid(mx, my)) return -1;
        return (int) (my - GRID_Y) / CELL * COLS + (int) (mx - GRID_X) / CELL;
    }

    /** A normal Minecraft slot click, so armor and offhand rules apply as usual. */
    private void clickSlot(int slot, int button) {
        // Inventory menu numbering: armor 5-8, hotbar 36-44, offhand 45.
        int index = slot < 9 ? 36 + slot : slot == 13 ? 45 : 5 + slot - 9;
        minecraft.gameMode.handleContainerInput(
                minecraft.player.inventoryMenu.containerId, index, button, ContainerInput.PICKUP, minecraft.player);
    }

    private void openCrafting() {
        ClientEvents.allowVanilla = true;
        try {
            minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
        } finally {
            ClientEvents.allowVanilla = false;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (canvasY(mouseY) < GRID_Y) {
            selectedTab = Math.clamp(selectedTab - (int) Math.signum(scrollY), 0, categories.size() - 1);
            scrollRow = 0;
        } else {
            scrollRow -= (int) Math.signum(scrollY); // clamped when drawn
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (minecraft.options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        double mx = canvasX(minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()));
        double my = canvasY(minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
        BagNetwork.Line line = lineAt(mx, my);
        if (line != null) {
            if (minecraft.options.keyDrop.matches(event)) {
                send(Kind.DROP, 0, line.item());
                return true;
            }
            for (int i = 0; i < 9; i++) {
                if (minecraft.options.keyHotbarSlots[i].matches(event)) {
                    send(Kind.TO_HOTBAR, i, line.item());
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }

    /** Anything still on the cursor goes back into the bag. */
    @Override
    public void removed() {
        hold = null;
        if (minecraft.player != null && !carried().isEmpty()) send(Kind.STORE_CARRIED, 0, ItemStack.EMPTY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
