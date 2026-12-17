package com.bottomlessbag.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.screens.Screen;

/** The mixin's way in to the package-private panel. */
public final class BagPanelRender {
    public static void render(Screen screen, PoseStack graphics, int mouseX, int mouseY) {
        BagPanel panel = ClientEvents.panel(screen);
        if (panel != null) panel.render(graphics, mouseX, mouseY);
    }
}
