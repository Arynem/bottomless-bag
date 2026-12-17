package com.bottomlessbag.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface ContainerAccessor {
    @Accessor("leftPos") int bottomlessbag$left();
    @Accessor("imageWidth") int bottomlessbag$width();
    @Invoker("getHoveredSlot") SlotWidget bottomlessbag$hoveredWidget();
}
