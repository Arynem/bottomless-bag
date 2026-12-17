package com.bottomlessbag.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface ContainerAccessor {
    @Accessor("leftPos") int bottomlessbag$left();
    @Accessor("imageWidth") int bottomlessbag$width();
    @Accessor("hoveredSlot") Slot bottomlessbag$hoveredSlot();
}
