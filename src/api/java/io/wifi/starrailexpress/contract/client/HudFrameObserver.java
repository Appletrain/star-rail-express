package io.wifi.starrailexpress.contract.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/** Optional frame observer. Drawing remains on the render thread. */
public interface HudFrameObserver {
    default void begin(GuiGraphics graphics) {}
    default void end() {}
    default void text(GuiGraphics graphics, Component text, float x, float y, int color, boolean shadow) {}
    default void sequence(GuiGraphics graphics, FormattedCharSequence text, float x, float y, int color, boolean shadow) {}
    default void fill(GuiGraphics graphics,int x,int y,int xx,int yy,int z,int color) {}
    default void texture(GuiGraphics graphics, ResourceLocation texture,int x,int xx,int y,int yy,int z,float u,float uu,float v,float vv,float red,float green,float blue,float alpha) {}
    default void sprite(GuiGraphics graphics,ResourceLocation sprite,int x,int y,int width,int height) {}
}
