package com.bottomlessbag.client;

import com.bottomlessbag.BottomlessBag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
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

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientBag.clear();
    }
}
