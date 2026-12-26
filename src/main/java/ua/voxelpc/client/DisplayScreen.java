package ua.voxelpc.client;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static org.lwjgl.glfw.GLFW.*;

final class DisplayScreen extends Panel {
    private int left,top,w,h,mx,my,mask;
    private boolean hidden;
    private void hostCursor(boolean hide) {
        if (hidden==hide) return;
        long window=minecraft.getWindow().getWindow();
        int mode=glfwGetInputMode(window,GLFW_CURSOR);
        if (hide && mode==GLFW_CURSOR_NORMAL) {
            glfwSetInputMode(window,GLFW_CURSOR,GLFW_CURSOR_HIDDEN);
            hidden=true;
        } else if (!hide) {
            if (mode==GLFW_CURSOR_HIDDEN) glfwSetInputMode(window,GLFW_CURSOR,GLFW_CURSOR_NORMAL);
            hidden=false;
        }
    }
    private final Set<Integer> held=new HashSet<>();
    DisplayScreen(VirtualPC machine) { super(machine); }
    @Override protected void init() {
        super.init();
        button(4,3,76,17,t("leave"),BLUE,this::onClose);
        button(width-82,3,78,17,t("power"),TEAL,()->minecraft.setScreen(new PowerScreen(vm,false)));
    }
    @Override public void tick() {
        if (!Workstation.nearby(vm)) { onClose(); return; }
        if (!vm.active()) minecraft.setScreen(new SetupScreen(vm));
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float pt) {
        g.fill(0,0,width,height,0xff060c10);
        g.fill(0,0,width,23,DARK);
        g.fill(0,22,width,23,TEAL);
        var frame=Video.frame(vm);
        String header="VoxelPC / "+vm.accelerator();
        if (frame!=null) {
            double scale=Math.min((width-2.0)/frame.width(),(height-25.0)/frame.height());
            w=(int)(frame.width()*scale); h=(int)(frame.height()*scale);
            left=(width-w)/2; top=23+(height-23-h)/2;
            g.blit(Video.TEXTURE,left,top,w,h,0,0,frame.width(),frame.height(),frame.width(),frame.height());
            String resolution="  /  "+frame.width()+" x "+frame.height();
            if (font.width(header+resolution)<=width-170) header+=resolution;
        } else {
            g.drawCenteredString(font,t("wait"),width/2,height/2,MINT);
        }
        boolean over=frame!=null && minecraft.isWindowActive() && inside(mouseX,mouseY);
        if(over && !hidden) move(mouseX,mouseY);
        hostCursor(over);
        g.drawCenteredString(font,header,width/2,8,MINT);
        super.render(g,mouseX,mouseY,pt);
    }
    private boolean inside(double x,double y) { return x>=left && x<left+w && y>=top && y<top+h; }
    private void move(double x,double y) {
        var r=vm.display(); var f=r==null?null:r.frame();
        if (f==null || w<1 || h<1) return;
        mx=(int)((x-left)*f.width()/w); my=(int)((y-top)*f.height()/h);
        r.pointer(mx,my,mask);
    }
    private int bit(int button) { return switch (button) { case 0->1; case 1->4; case 2->2; default->0; }; }
    @Override public boolean mouseClicked(double x,double y,int btn) {
        if (!inside(x,y)) return super.mouseClicked(x,y,btn);
        mask|=bit(btn); move(x,y); return true;
    }
    @Override public boolean mouseReleased(double x,double y,int btn) {
        if ((mask&bit(btn))==0) return super.mouseReleased(x,y,btn);
        mask&=~bit(btn); move(x,y); return true;
    }
    @Override public void mouseMoved(double x,double y) { if (inside(x,y) || mask!=0) move(x,y); }
    @Override public boolean mouseDragged(double x,double y,int btn,double dx,double dy) {
        if (mask!=0) { move(x,y); return true; }
        return super.mouseDragged(x,y,btn,dx,dy);
    }
    @Override public boolean mouseScrolled(double x,double y,double delta) {
        if (!inside(x,y)) return false;
        int wheel=delta>0?8:16;
        mask|=wheel; move(x,y); mask&=~wheel; move(x,y); return true;
    }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean keyPressed(int code,int scan,int mods) {
        if (code==GLFW_KEY_F8) { onClose(); return true; }
        int key=sym(code); var link=vm.display();
        if (key!=0 && link!=null && held.add(key)) link.key(key,true);
        return true;
    }
    @Override public boolean keyReleased(int code,int scan,int mods) {
        int key=sym(code); var link=vm.display();
        if (link!=null && held.remove(key)) link.key(key,false);
        return true;
    }
    @Override public boolean charTyped(char c,int mods) { return true; }
    @Override public void removed() {
        hostCursor(false);
        var link=vm.display();
        if (link!=null) {
            for (int key:held) link.key(key,false);
            link.pointer(mx,my,0);
        }
        held.clear(); mask=0;
        super.removed();
    }

    static int sym(int c) {
        if (c>=65 && c<=90) return c+32;
        if (c>=32 && c<127) return c;
        if (c>=GLFW_KEY_F1 && c<=GLFW_KEY_F24) return 0xffbe+c-GLFW_KEY_F1;
        if (c>=GLFW_KEY_KP_0 && c<=GLFW_KEY_KP_9) return 0xffb0+c-GLFW_KEY_KP_0;
        return switch(c) {
            case GLFW_KEY_ENTER -> 0xff0d; case GLFW_KEY_ESCAPE -> 0xff1b;
            case GLFW_KEY_TAB -> 0xff09; case GLFW_KEY_BACKSPACE -> 0xff08;
            case GLFW_KEY_DELETE -> 0xffff; case GLFW_KEY_INSERT -> 0xff63;
            case GLFW_KEY_HOME -> 0xff50; case GLFW_KEY_END -> 0xff57;
            case GLFW_KEY_PAGE_UP -> 0xff55; case GLFW_KEY_PAGE_DOWN -> 0xff56;
            case GLFW_KEY_LEFT -> 0xff51; case GLFW_KEY_UP -> 0xff52;
            case GLFW_KEY_RIGHT -> 0xff53; case GLFW_KEY_DOWN -> 0xff54;
            case GLFW_KEY_LEFT_SHIFT -> 0xffe1; case GLFW_KEY_RIGHT_SHIFT -> 0xffe2;
            case GLFW_KEY_LEFT_CONTROL -> 0xffe3; case GLFW_KEY_RIGHT_CONTROL -> 0xffe4;
            case GLFW_KEY_LEFT_ALT -> 0xffe9; case GLFW_KEY_RIGHT_ALT -> 0xffea;
            case GLFW_KEY_LEFT_SUPER -> 0xffeb; case GLFW_KEY_RIGHT_SUPER -> 0xffec;
            case GLFW_KEY_CAPS_LOCK -> 0xffe5; case GLFW_KEY_NUM_LOCK -> 0xff7f;
            case GLFW_KEY_SCROLL_LOCK -> 0xff14; case GLFW_KEY_PAUSE -> 0xff13;
            case GLFW_KEY_KP_ENTER -> 0xff8d; case GLFW_KEY_KP_ADD -> 0xffab;
            case GLFW_KEY_KP_SUBTRACT -> 0xffad; case GLFW_KEY_KP_MULTIPLY -> 0xffaa;
            case GLFW_KEY_KP_DECIMAL -> 0xffae; case GLFW_KEY_KP_DIVIDE -> 0xffaf;
            default -> 0;
        };
    }
}
