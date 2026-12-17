package com.bottomlessbag.mixin;

import com.bottomlessbag.client.BagPanelRender;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the bag panel with the container's background, so the item on the cursor stays on top. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderBg(Lnet/minecraft/client/gui/GuiGraphics;FII)V"))
    private void bottomlessbag$panel(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo info) {
        BagPanelRender.render((AbstractContainerScreen<?>) (Object) this, graphics, mouseX, mouseY);
    }
}
