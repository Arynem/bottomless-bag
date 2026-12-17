package com.bottomlessbag.client;

import com.bottomlessbag.BagNetwork;
import com.bottomlessbag.BagNetwork.Kind;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.bottomlessbag.mixin.ContainerAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A small version of the bag shown beside furnaces, crafting tables, chests and every other container.
 * Click an item to send it to the hotbar; hold or drag to carry it to any slot.
 */
final class BagPanel {
    private static final int COLS = 5, CELL = 18, PAD = 4;
    private static final int WIDTH = COLS * CELL + PAD * 2 + 4;
    private static final int TITLE = 12;
    private static final int MAX_ROWS = 6;

    private final AbstractContainerScreen<?> screen;
    private List<Categories.Category> categories;
    private int scrollRow;
    private Hold hold;
    /** Where the panel sits on screen, and how far it is shrunk to fit. */
    private float x, y, scale = 1;
    private int rows, tabRows, height;

    BagPanel(AbstractContainerScreen<?> screen) {
        this.screen = screen;
    }

    private Minecraft mc() { return Minecraft.getInstance(); }

    private Slot hoveredSlot() {
        var widget = access().bottomlessbag$hoveredWidget();
        return widget == null ? null : widget.slot();
    }

    private ContainerAccessor access() { return (ContainerAccessor) screen; }

    private void layout() {
        if (categories == null) categories = Categories.build(mc());
        BagScreen.selectedTab = Math.clamp(BagScreen.selectedTab, 0, categories.size() - 1);
        tabRows = Mth.positiveCeilDiv(categories.size(), COLS);
        int fixed = TITLE + tabRows * CELL + PAD * 3;
        rows = Math.clamp((screen.height - fixed - 8) / CELL, 2, MAX_ROWS);
        height = fixed + rows * CELL;
        int right = access().bottomlessbag$left() + access().bottomlessbag$width();
        float room = screen.width - right - 4;
        scale = Math.min(Math.clamp(room / WIDTH, 0.6F, 1F), (screen.height - 4) / (float) height);
        x = Math.min(right + 2, screen.width - WIDTH * scale - 2);
        y = Math.max(2, (screen.height - height * scale) / 2);
    }

    private double px(double mouseX) { return (mouseX - x) / scale; }
    private double py(double mouseY) { return (mouseY - y) / scale; }

    boolean contains(double mouseX, double mouseY) {
        double mx = px(mouseX), my = py(mouseY);
        return mx >= 0 && my >= 0 && mx < WIDTH && my < height;
    }

    private int gridY() { return TITLE + tabRows * CELL + PAD * 2; }

    private static boolean inside(double mx, double my, int x, int y) {
        return mx >= x && my >= y && mx < x + CELL && my < y + CELL;
    }

    private int tabAt(double mx, double my) {
        for (int i = 0; i < categories.size(); i++) {
            if (inside(mx, my, PAD + i % COLS * CELL, TITLE + PAD + i / COLS * CELL)) return i;
        }
        return -1;
    }

    /** Grid cell number under a panel position, or -1. */
    private int cellAt(double mx, double my) {
        for (int n = 0; n < rows * COLS; n++) {
            if (inside(mx, my, PAD + n % COLS * CELL, gridY() + n / COLS * CELL)) return n;
        }
        return -1;
    }

    private BagNetwork.Line lineIn(List<BagNetwork.Line> lines, int cell) {
        int i = scrollRow * COLS + cell;
        return cell >= 0 && i < lines.size() ? lines.get(i) : null;
    }

    private List<BagNetwork.Line> shown() {
        return BagScreen.filtered(categories.get(BagScreen.selectedTab));
    }

    private void send(Kind kind, int slot, ItemStack item) {
        ClientPlayNetworking.send(new BagNetwork.Action(kind, slot, item));
    }

    private ItemStack carried() { return screen.getMenu().getCarried(); }

    void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        layout();
        if (hold != null) hold.update(mouseX, mouseY);
        double mx = px(mouseX), my = py(mouseY);
        List<BagNetwork.Line> lines = shown();
        scrollRow = Math.clamp(scrollRow, 0, Math.max(0, Mth.positiveCeilDiv(lines.size(), COLS) - rows));

        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.fill(0, 0, WIDTH, height, 0xE6101216);
        g.outline(0, 0, WIDTH, height, contains(mouseX, mouseY) && !carried().isEmpty() ? 0xFFE8C872 : 0x60FFFFFF);
        g.centeredText(mc().font, categories.get(BagScreen.selectedTab).name(), WIDTH / 2, 3, 0xFFE8C872);
        for (int i = 0; i < categories.size(); i++) {
            int cx = PAD + i % COLS * CELL, cy = TITLE + PAD + i / COLS * CELL;
            cell(g, cx, cy, i == BagScreen.selectedTab || inside(mx, my, cx, cy));
            g.item(categories.get(i).icon(), cx + 1, cy + 1);
        }
        int over = cellAt(mx, my);
        for (int n = 0; n < rows * COLS; n++) {
            int cx = PAD + n % COLS * CELL, cy = gridY() + n / COLS * CELL;
            BagNetwork.Line line = lineIn(lines, n);
            cell(g, cx, cy, n == over);
            if (line == null) continue;
            g.item(line.item(), cx + 1, cy + 1);
            g.itemDecorations(mc().font, line.item(), cx + 1, cy + 1,
                    line.count() > 1 ? BagScreen.shortCount(line.count()) : null);
            if (line.favorite()) {
                g.nextStratum(); // above the item
                g.text(mc().font, "★", cx, cy, 0xFFE8C872);
            }
        }
        int max = Math.max(0, Mth.positiveCeilDiv(lines.size(), COLS) - rows);
        if (max > 0) {
            int track = rows * CELL, bx = PAD + COLS * CELL + 1;
            int thumb = Math.max(8, track * rows / (rows + max));
            g.fill(bx, gridY() + (track - thumb) * scrollRow / max, bx + 2,
                    gridY() + (track - thumb) * scrollRow / max + thumb, 0xFFE8C872);
        }
        g.pose().popMatrix();
        BagNetwork.Line hovered = lineIn(lines, over);
        if (hovered != null && hold == null && carried().isEmpty()) {
            g.setTooltipForNextFrame(mc().font, hovered.item(), mouseX, mouseY);
        }
    }

    private static void cell(GuiGraphicsExtractor g, int x, int y, boolean highlight) {
        g.fill(x, y, x + CELL - 1, y + CELL - 1, highlight ? 0x60FFFFFF : 0x28FFFFFF);
    }

    /** Returns true if the press belonged to the panel. */
    boolean mousePressed(double mouseX, double mouseY, int button) {
        layout();
        if (!contains(mouseX, mouseY)) return false;
        double mx = px(mouseX), my = py(mouseY);
        int tab = tabAt(mx, my);
        if (tab >= 0) {
            BagScreen.selectedTab = tab;
            scrollRow = 0;
            return true;
        }
        if (!carried().isEmpty()) {
            send(Kind.STORE_CARRIED, 0, ItemStack.EMPTY);
            return true;
        }
        int cell = cellAt(mx, my);
        BagNetwork.Line line = lineIn(shown(), cell);
        if (line == null) return true;
        ItemStack item = line.item();
        if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) send(Kind.FAVORITE, 0, item);
        else if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            hold = new Hold(cell, mouseX, mouseY,
                    () -> send(Kind.QUICK_HOTBAR, 0, item), () -> send(Kind.PICKUP, 0, item));
        }
        return true;
    }

    /** Returns true if the release belonged to the panel. */
    boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (hold == null) return contains(mouseX, mouseY);
        Hold ended = hold;
        hold = null;
        if (!ended.release()) return true;
        Slot slot = hoveredSlot();
        if (slot != null && !contains(mouseX, mouseY)) {
            mc().gameMode.handleContainerInput(screen.getMenu().containerId, slot.index, 0, ContainerInput.PICKUP, mc().player);
        } else if (contains(mouseX, mouseY) && !ended.startedOn(cellAt(px(mouseX), py(mouseY)))) {
            send(Kind.STORE_CARRIED, 0, ItemStack.EMPTY);
        }
        return true; // released anywhere else: keep it on the cursor
    }

    boolean dragging() { return hold != null; }

    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!contains(mouseX, mouseY)) return false;
        if (py(mouseY) < gridY()) {
            BagScreen.selectedTab = Math.clamp(BagScreen.selectedTab - (int) Math.signum(amount), 0, categories.size() - 1);
            scrollRow = 0;
        } else {
            scrollRow -= (int) Math.signum(amount); // clamped when drawn
        }
        return true;
    }

    boolean keyPressed(KeyEvent event, double mouseX, double mouseY) {
        if (categories == null || !contains(mouseX, mouseY) || !carried().isEmpty()) return false;
        BagNetwork.Line line = lineIn(shown(), cellAt(px(mouseX), py(mouseY)));
        if (line == null) return false;
        var options = mc().options;
        if (options.keyDrop.matches(event)) {
            send(Kind.DROP, 0, line.item());
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (options.keyHotbarSlots[i].matches(event)) {
                send(Kind.TO_HOTBAR, i, line.item());
                return true;
            }
        }
        return false;
    }
}
