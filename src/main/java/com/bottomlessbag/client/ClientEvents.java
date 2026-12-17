package com.bottomlessbag.client;

import com.bottomlessbag.BottomlessBag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid = BottomlessBag.ID, value = Dist.CLIENT)
public final class ClientEvents {
    /** Set while the Crafting button opens the normal inventory. */
    static boolean allowVanilla;

    @SubscribeEvent
    static void onOpen(ScreenEvent.Opening event) {
        var player = Minecraft.getInstance().player;
        if (allowVanilla || player == null || player.isCreative() || player.isSpectator()) return;
        if (event.getNewScreen() instanceof InventoryScreen) event.setNewScreen(new BagScreen());
    }

    /** The bag panel of the container screen that is open, if any. */
    private static BagPanel panel;
    private static net.minecraft.client.gui.screens.Screen panelFor;

    private static BagPanel panel(net.minecraft.client.gui.screens.Screen screen) {
        var player = Minecraft.getInstance().player;
        if (!(screen instanceof AbstractContainerScreen<?> container) || player == null
                || player.isCreative() || player.isSpectator()) return null;
        if (panelFor != screen) {
            panelFor = screen;
            panel = new BagPanel(container);
        }
        return panel;
    }

    // Drawn with the container's background, so the item on the cursor stays on top of it.
    @SubscribeEvent
    static void onBackground(ContainerScreenEvent.Render.Background event) {
        BagPanel p = panel(event.getContainerScreen());
        if (p != null) p.render(event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
    }

    @SubscribeEvent
    static void onRendered(ScreenEvent.Render.Post event) {
        BagPanel p = panel(event.getScreen());
        if (p != null) p.renderTooltip(event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
    }

    @SubscribeEvent
    static void onPress(ScreenEvent.MouseButtonPressed.Pre event) {
        BagPanel p = panel(event.getScreen());
        if (p != null && p.mousePressed(event.getMouseX(), event.getMouseY(), event.getButton())) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onRelease(ScreenEvent.MouseButtonReleased.Pre event) {
        BagPanel p = panel(event.getScreen());
        if (p != null && p.mouseReleased(event.getMouseX(), event.getMouseY(), event.getButton())) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onDrag(ScreenEvent.MouseDragged.Pre event) {
        BagPanel p = panel(event.getScreen());
        if (p != null && p.dragging()) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onScroll(ScreenEvent.MouseScrolled.Pre event) {
        BagPanel p = panel(event.getScreen());
        if (p != null && p.mouseScrolled(event.getMouseX(), event.getMouseY(), event.getScrollDeltaY())) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onKey(ScreenEvent.KeyPressed.Pre event) {
        BagPanel p = panel(event.getScreen());
        if (p == null) return;
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        double x = mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth();
        double y = mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight();
        if (p.keyPressed(event.getKeyCode(), event.getScanCode(), x, y)) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onClose(ScreenEvent.Closing event) {
        if (event.getScreen() == panelFor) {
            panel = null;
            panelFor = null;
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientBag.clear();
    }
}
