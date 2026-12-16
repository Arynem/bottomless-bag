package com.bottomlessbag.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** The few drawing calls the bag screen needs, on this version's PoseStack. */
final class Gfx {
    private final PoseStack pose;

    Gfx(PoseStack pose) { this.pose = pose; }

    PoseStack pose() { return pose; }
    void fill(int x1, int y1, int x2, int y2, int color) { GuiComponent.fill(pose, x1, y1, x2, y2, color); }

    void renderOutline(int x, int y, int w, int h, int color) {
        fill(x, y, x + w, y + 1, color);
        fill(x, y + h - 1, x + w, y + h, color);
        fill(x, y + 1, x + 1, y + h - 1, color);
        fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    void drawString(Font font, String text, int x, int y, int color) { font.drawShadow(pose, text, x, y, color); }
    void drawString(Font font, Component text, int x, int y, int color) { font.drawShadow(pose, text, x, y, color); }
    void drawString(Font font, FormattedCharSequence text, int x, int y, int color) { font.drawShadow(pose, text, x, y, color); }
    void drawCenteredString(Font font, Component text, int x, int y, int color) {
        font.drawShadow(pose, text, x - font.width(text) / 2F, y, color);
    }

    void renderItem(ItemStack stack, int x, int y) {
        Minecraft.getInstance().getItemRenderer().renderAndDecorateItem(pose, stack, x, y);
    }

    void renderItemDecorations(Font font, ItemStack stack, int x, int y) { renderItemDecorations(font, stack, x, y, null); }
    void renderItemDecorations(Font font, ItemStack stack, int x, int y, String text) {
        Minecraft.getInstance().getItemRenderer().renderGuiItemDecorations(pose, font, stack, x, y, text);
    }

    void enableScissor(int x1, int y1, int x2, int y2) { GuiComponent.enableScissor(x1, y1, x2, y2); }
    void disableScissor() { GuiComponent.disableScissor(); }
}
