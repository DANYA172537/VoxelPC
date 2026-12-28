package ua.voxelpc.client;

import java.nio.file.*;
import java.io.*;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class Panel extends Screen {
    static final int DARK=0xff16272f, BLUE=0xff203e48, TEAL=0xff157b76, MINT=0xff89edcb,
        CREAM=0xfff2ead6, ORANGE=0xffffae61, MUTED=0xffa9c0bf, LIGHT=0xffe7f2e8;
    static final int W=302, H=214;
    int x,y;
    final VirtualPC vm;
    Panel(VirtualPC vm) {
        super(Component.literal("VoxelPC")); this.vm=vm;
    }
    static Component t(String key, Object... values) { return Component.translatable("voxelpc."+key,values); }
    @Override public boolean isPauseScreen() { return false; }
    @Override protected void init() { x=(width-W)/2; y=(height-H)/2; }
    @Override public void tick() {
        if (minecraft.player==null || minecraft.level==null || !minecraft.player.isAlive()) onClose();
    }
    Button button(int left,int top,int w,int h,Component name,int color,Runnable action) {
        return addRenderableWidget(new Key(left,top,w,h,name,color,action));
    }
    void openFolder(Path folder) {
        try {
            Files.createDirectories(folder);
            Util.getPlatform().openFile(folder.toFile());
        } catch (IOException e) {
            if (minecraft.player!=null) minecraft.player.displayClientMessage(Component.literal(e.toString()),true);
        }
    }
    void text(GuiGraphics g, Component s, int dx, int dy, int w, int color) {
        g.drawString(font,font.substrByWidth(s,w).getString(),x+dx,y+dy,color,false);
    }
    void label(GuiGraphics g,String s,int dx,int dy,int color) {
        g.drawString(font,s,x+dx,y+dy,color,false);
    }
    void panel(GuiGraphics g,Component name,int marker) {
        renderBackground(g);
        g.fill(x-2,y-2,x+W+2,y+H+2,0xff0a141b);
        g.fill(x,y,x+W,y+H,CREAM);
        g.fill(x+4,y+4,x+W-4,y+H-4,DARK);
        g.fill(x+4,y+4,x+W-4,y+28,BLUE);
        for(int i=0;i<3;i++) g.fill(x+12+i*5,y+11,x+15+i*5,y+21,i==2?ORANGE:MINT);
        label(g,"VoxelPC",32,12,CREAM);
        text(g,name,93,12,141,MUTED);
        label(g,"#"+vm.id.toString().substring(0,8),W-64,12,marker);
    }
    final class Key extends Button {
        private final int bg;
        Key(int x,int y,int w,int h,Component name,int color,Runnable action) {
            super(x,y,w,h,name,b -> action.run(),DEFAULT_NARRATION);
            bg=color;
            setTooltipDelay(700);
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float tick) {
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            int base=active?bg:BLUE;
            g.fill(x,y,x+w,y+h,0xff09171e);
            g.fill(x,y,x+w,y+h-1,base);
            g.fill(x,y,x+w,y+1,0x33ffffff);
            if (isHoveredOrFocused() && active) {
                g.fill(x,y,x+w,y+h-1,0x22ffffff);
                g.fill(x,y+h-2,x+w,y+h-1,bg==ORANGE?CREAM:MINT);
            }
            String s=font.substrByWidth(getMessage(),w-4).getString();
            g.drawString(font,s,x+(w-font.width(s))/2,y+(h-8)/2,active?(bg==ORANGE?DARK:LIGHT):0xff839795,false);
        }
    }
}
