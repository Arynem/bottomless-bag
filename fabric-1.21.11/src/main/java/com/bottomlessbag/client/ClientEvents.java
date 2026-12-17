package com.bottomlessbag.client;

import com.bottomlessbag.BagNetwork;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;

public final class ClientEvents implements ClientModInitializer {
    /** Set while the Crafting button opens the normal inventory. */
    static boolean allowVanilla;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(BagNetwork.Sync.TYPE, (packet, context) -> ClientBag.accept(packet));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientBag.clear());
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> hook(screen));
    }

    /** The bag panel of the container screen that is open, if any. */
    private static BagPanel panel;
    private static Screen panelFor;

    public static BagPanel panel(Screen screen) {
        var player = Minecraft.getInstance().player;
        if (!(screen instanceof AbstractContainerScreen<?> container) || player == null
                || player.isCreative() || player.isSpectator()) return null;
        if (panelFor != screen) {
            panelFor = screen;
            panel = new BagPanel(container);
        }
        return panel;
    }

    /** Fabric drops a screen's listeners whenever it is rebuilt, so this runs on every init. */
    private static void hook(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?>)) return;
        ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
            BagPanel p = panel(s);
            return p == null || !p.mousePressed(event.x(), event.y(), event.button());
        });
        ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
            BagPanel p = panel(s);
            return p == null || !p.mouseReleased(event.x(), event.y(), event.button());
        });
        ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, horizontal, vertical) -> {
            BagPanel p = panel(s);
            return p == null || !p.mouseScrolled(x, y, vertical);
        });
        ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
            BagPanel p = panel(s);
            if (p == null) return true;
            var mc = Minecraft.getInstance();
            var window = mc.getWindow();
            double x = mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth();
            double y = mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight();
            return !p.keyPressed(event, x, y);
        });
        ScreenEvents.remove(screen).register(s -> {
            if (s == panelFor) {
                panel = null;
                panelFor = null;
            }
        });
    }

    public static Screen replace(Screen screen) {
        var player = Minecraft.getInstance().player;
        if (allowVanilla || player == null || player.isCreative() || player.isSpectator()) return screen;
        return screen instanceof InventoryScreen ? new BagScreen() : screen;
    }
}
