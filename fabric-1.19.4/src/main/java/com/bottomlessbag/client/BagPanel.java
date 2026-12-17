package com.bottomlessbag.client;

import com.bottomlessbag.BagNetwork;
import com.bottomlessbag.BagNetwork.Kind;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.bottomlessbag.mixin.ContainerAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ClickType;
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

    private ContainerAccessor access() { return (ContainerAccessor) screen; }

    private void layout() {
        if (categories == null) categories = Categories.build(mc());
        BagScreen.selectedTab = Mth.clamp(BagScreen.selectedTab, 0, categories.size() - 1);
        tabRows = Mth.positiveCeilDiv(categories.size(), COLS);
        int fixed = TITLE + tabRows * CELL + PAD * 3;
        rows = Mth.clamp((screen.height - fixed - 8) / CELL, 2, MAX_ROWS);
        height = fixed + rows * CELL;
        int right = access().bottomlessbag$left() + access().bottomlessbag$width();
        float room = screen.width - right - 4;
        scale = Math.min(Mth.clamp(room / WIDTH, 0.6F, 1F), (screen.height - 4) / (float) height);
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
        ClientPlayNetworking.send(BagNetwork.ACTION, new BagNetwork.Action(kind, slot, item).write());
    }

    private ItemStack carried() { return screen.getMenu().getCarried(); }

    void render(PoseStack stack, int mouseX, int mouseY) {
        Gfx g = new Gfx(stack);
        layout();
        if (hold != null) hold.update(mouseX, mouseY);
        double mx = px(mouseX), my = py(mouseY);
        List<BagNetwork.Line> lines = shown();
        scrollRow = Mth.clamp(scrollRow, 0, Math.max(0, Mth.positiveCeilDiv(lines.size(), COLS) - rows));

        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.fill(0, 0, WIDTH, height, 0xE6101216);
        g.renderOutline(0, 0, WIDTH, height, contains(mouseX, mouseY) && !carried().isEmpty() ? 0xFFE8C872 : 0x60FFFFFF);
        g.drawCenteredString(mc().font, categories.get(BagScreen.selectedTab).name(), WIDTH / 2, 3, 0xFFE8C872);
        for (int i = 0; i < categories.size(); i++) {
            int cx = PAD + i % COLS * CELL, cy = TITLE + PAD + i / COLS * CELL;
            cell(g, cx, cy, i == BagScreen.selectedTab || inside(mx, my, cx, cy));
            g.renderItem(categories.get(i).icon(), cx + 1, cy + 1);
        }
        int over = cellAt(mx, my);
        for (int n = 0; n < rows * COLS; n++) {
            int cx = PAD + n % COLS * CELL, cy = gridY() + n / COLS * CELL;
            BagNetwork.Line line = lineIn(lines, n);
            cell(g, cx, cy, n == over);
            if (line == null) continue;
            g.renderItem(line.item(), cx + 1, cy + 1);
            g.renderItemDecorations(mc().font, line.item(), cx + 1, cy + 1,
                    line.count() > 1 ? BagScreen.shortCount(line.count()) : null);
            if (line.favorite()) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                g.drawString(mc().font, "★", cx, cy, 0xFFE8C872);
                g.pose().popPose();
            }
        }
        int max = Math.max(0, Mth.positiveCeilDiv(lines.size(), COLS) - rows);
        if (max > 0) {
            int track = rows * CELL, bx = PAD + COLS * CELL + 1;
            int thumb = Math.max(8, track * rows / (rows + max));
            g.fill(bx, gridY() + (track - thumb) * scrollRow / max, bx + 2,
                    gridY() + (track - thumb) * scrollRow / max + thumb, 0xFFE8C872);
        }
        g.pose().popPose();
    }

    private static void cell(Gfx g, int x, int y, boolean highlight) {
        g.fill(x, y, x + CELL - 1, y + CELL - 1, highlight ? 0x60FFFFFF : 0x28FFFFFF);
    }

    void renderTooltip(PoseStack stack, int mouseX, int mouseY) {
        if (hold != null || !carried().isEmpty()) return;
        BagNetwork.Line line = lineIn(shown(), cellAt(px(mouseX), py(mouseY)));
        if (line != null) screen.renderComponentTooltip(stack, screen.getTooltipFromItem(line.item()), mouseX, mouseY);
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
        if (button == 1) send(Kind.FAVORITE, 0, item);
        else if (button == 0) {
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
        Slot slot = access().bottomlessbag$hoveredSlot();
        if (slot != null && !contains(mouseX, mouseY)) {
            mc().gameMode.handleInventoryMouseClick(screen.getMenu().containerId, slot.index, 0, ClickType.PICKUP, mc().player);
        } else if (contains(mouseX, mouseY) && !ended.startedOn(cellAt(px(mouseX), py(mouseY)))) {
            send(Kind.STORE_CARRIED, 0, ItemStack.EMPTY);
        }
        return true; // released anywhere else: keep it on the cursor
    }

    boolean dragging() { return hold != null; }

    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!contains(mouseX, mouseY)) return false;
        if (py(mouseY) < gridY()) {
            BagScreen.selectedTab = Mth.clamp(BagScreen.selectedTab - (int) Math.signum(amount), 0, categories.size() - 1);
            scrollRow = 0;
        } else {
            scrollRow -= (int) Math.signum(amount); // clamped when drawn
        }
        return true;
    }

    boolean keyPressed(int keyCode, int scanCode, double mouseX, double mouseY) {
        if (categories == null || !contains(mouseX, mouseY) || !carried().isEmpty()) return false;
        BagNetwork.Line line = lineIn(shown(), cellAt(px(mouseX), py(mouseY)));
        if (line == null) return false;
        var options = mc().options;
        if (options.keyDrop.matches(keyCode, scanCode)) {
            send(Kind.DROP, 0, line.item());
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (options.keyHotbarSlots[i].matches(keyCode, scanCode)) {
                send(Kind.TO_HOTBAR, i, line.item());
                return true;
            }
        }
        return false;
    }
}
