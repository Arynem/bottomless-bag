package com.bottomlessbag.mixin;

import com.bottomlessbag.client.BagPanelRender;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the bag panel with the container's background, so the item on the cursor stays on top. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Inject(method = "extractContents", at = @At("HEAD"))
    private void bottomlessbag$panel(GuiGraphicsExtractor graphics, CallbackInfo info) {
        BagPanelRender.render((AbstractContainerScreen<?>) (Object) this, graphics, graphics.mouseX(), graphics.mouseY());
    }
}
