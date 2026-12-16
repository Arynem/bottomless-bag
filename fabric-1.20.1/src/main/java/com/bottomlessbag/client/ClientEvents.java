package com.bottomlessbag.client;

import com.bottomlessbag.BagNetwork;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

public final class ClientEvents implements ClientModInitializer {
    /** Set while the Crafting button opens the normal inventory. */
    static boolean allowVanilla;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(BagNetwork.SYNC, (client, handler, buf, sender) -> {
            var packet = BagNetwork.Sync.read(buf);
            client.execute(() -> ClientBag.accept(packet));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientBag.clear());
    }

    public static Screen replace(Screen screen) {
        var player = Minecraft.getInstance().player;
        if (allowVanilla || player == null || player.isCreative() || player.isSpectator()) return screen;
        return screen instanceof InventoryScreen ? new BagScreen() : screen;
    }
}
