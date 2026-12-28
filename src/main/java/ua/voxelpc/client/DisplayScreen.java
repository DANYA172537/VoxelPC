package ua.voxelpc.client;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import static org.lwjgl.glfw.GLFW.*;

final class DisplayScreen extends Panel {
    private static final int BAR=23, TRAY_H=166;
    private GuestViewport view;
    private int mx,my,mask;
    private boolean hidden, immersive, pixel, tray, trayReady;
    private long hintUntil;
    private final Set<Integer> held=new HashSet<>(), localKeys=new HashSet<>();

    DisplayScreen(VirtualPC machine) { super(machine); }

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
    @Override protected void init() {
        super.init();
        view=null;
        if (tray) { initTray(); return; }
        if (immersive) return;
        button(3,3,60,17,t("leave"),BLUE,this::onClose);
        button(66,3,70,17,t("view.hide"),BLUE,this::toggleBar);
        button(139,3,70,17,t("view.keys"),TEAL,this::toggleTray);
        button(width-108,3,48,17,t(pixel?"view.pixel":"view.fit"),pixel?TEAL:BLUE,()->{
            pixel=!pixel; rebuildWidgets();
        }).setTooltip(Tooltip.create(t(pixel?"view.pixel_hint":"view.fit_hint")));
        button(width-57,3,54,17,t("power"),BLUE,()->minecraft.setScreen(new PowerScreen(vm,false)));
    }

    private void toggleBar() {
        if (tray) return;
        immersive=!immersive;
        if (immersive) hintUntil=Util.getMillis()+2800;
        rebuildWidgets();
    }

    private void toggleTray() {
        releaseGuest();
        tray=!tray;
        if (tray) hostCursor(false);
        rebuildWidgets();
    }

    private void initTray() {
        trayReady=vm.display()!=null;
        y=(height-TRAY_H)/2;
        button(x+W-30,y+5,22,17,Component.literal("X"),BLUE,this::toggleTray);
        for(int i=0;i<12;i++) shortcut(i,12,31,"F"+(i+1),GLFW_KEY_F1+i);
        shortcut(0,6,53,"Win",GLFW_KEY_LEFT_SUPER);
        shortcut(1,6,53,"Menu",GLFW_KEY_MENU);
        shortcut(2,6,53,"Esc",GLFW_KEY_ESCAPE);
        shortcut(3,6,53,"Del",GLFW_KEY_DELETE);
        shortcut(4,6,53,"Ins",GLFW_KEY_INSERT);
        shortcut(5,6,53,"Pause",GLFW_KEY_PAUSE);
        shortcut(0,3,75,"Alt + Tab",GLFW_KEY_LEFT_ALT,GLFW_KEY_TAB);
        shortcut(1,3,75,"Alt + F4",GLFW_KEY_LEFT_ALT,GLFW_KEY_F4);
        shortcut(2,3,75,"Print Screen",GLFW_KEY_PRINT_SCREEN);
        shortcut(0,3,97,"Ctrl + Esc",GLFW_KEY_LEFT_CONTROL,GLFW_KEY_ESCAPE);
        shortcut(1,3,97,"Ctrl + Shift + Esc",GLFW_KEY_LEFT_CONTROL,GLFW_KEY_LEFT_SHIFT,GLFW_KEY_ESCAPE);
        shortcut(2,3,97,"Ctrl + Alt + Del",GLFW_KEY_LEFT_CONTROL,GLFW_KEY_LEFT_ALT,GLFW_KEY_DELETE);
        for(int i=0;i<3;i++) shortcut(i,3,119,"Ctrl + Alt + F"+(i+1),
                GLFW_KEY_LEFT_CONTROL,GLFW_KEY_LEFT_ALT,GLFW_KEY_F1+i);
    }

    private void shortcut(int column,int columns,int row,String title,int... keys) {
        int step=(W-14)/columns;
        button(x+8+column*step,y+row,step-2,19,Component.literal(title),row==31?TEAL:BLUE,()->{
            var link=vm.display();
            if (link==null) return;
            // No host key injection. Modifiers are released last, in reverse order.
            for (int code:keys) link.key(sym(code),true);
            for (int i=keys.length-1;i>=0;i--) link.key(sym(keys[i]),false);
            toggleTray();
        }).active=trayReady;
    }

    private void drawTray(GuiGraphics g) {
        g.fill(0,0,width,height,0x98030a0f);
        g.fill(x-1,y-1,x+W+1,y+TRAY_H+1,TEAL);
        g.fill(x,y,x+W,y+TRAY_H,DARK);
        g.fill(x,y,x+W,y+26,BLUE);
        label(g,"F9",10,9,MINT);
        text(g,t("view.send"),32,9,W-86,LIGHT);
        text(g,t("view.help"),9,148,W-18,MUTED);
    }
    @Override public void tick() {
        if (!Workstation.nearby(vm)) { onClose(); return; }
        if (!vm.active()) { minecraft.setScreen(new SetupScreen(vm)); return; }
        if (!minecraft.isWindowActive()) {
            releaseGuest();
            localKeys.clear();
            hostCursor(false);
        }
        if (tray && trayReady!=(vm.display()!=null)) rebuildWidgets();
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float pt) {
        g.fill(0,0,width,height,0xff060c10);
        var frame=Video.frame(vm);
        if (frame!=null) {
            var window=minecraft.getWindow();
            int fw=frame.width(), fh=frame.height();
            view=GuestViewport.fit(fw,fh,width,height,Math.max(1,window.getWidth()),
                    Math.max(1,window.getHeight()),immersive?0:BAR,pixel);
            g.pose().pushPose();
            g.pose().translate(view.left(),view.top(),0);
            g.pose().scale((float)(view.width()/fw),(float)(view.height()/fh),1);
            g.blit(Video.TEXTURE,0,0,fw,fh,0,0,fw,fh,fw,fh);
            g.pose().popPose();
        } else {
            view=null;
            g.drawCenteredString(font,t("wait"),width/2,height/2,MINT);
        }
        // Minecraft truncates the render arguments to GUI units. Use the real
        // subpixel coordinates for edge detection and the first pointer event.
        var win=minecraft.getWindow();
        double px=minecraft.mouseHandler.xpos()*width/Math.max(1,win.getScreenWidth());
        double py=minecraft.mouseHandler.ypos()*height/Math.max(1,win.getScreenHeight());
        boolean over=inside(px,py);
        if (over && !hidden) move(px,py);
        hostCursor(over);
        if (tray) {
            drawTray(g);
        } else if (!immersive) {
            g.fill(0,0,width,BAR,DARK);
            g.fill(0,BAR-1,width,BAR,TEAL);
            String resolution=frame==null?"":frame.width()+" x "+frame.height();
            String header="VoxelPC  /  "+vm.accelerator()+(frame==null?"":"  /  "+resolution);
            int available=width-325;
            if (font.width(header)>available) header=resolution;
            if (font.width(header)<=available) g.drawCenteredString(font,header,209+(width-317)/2,8,MINT);
        } else if (Util.getMillis()<hintUntil) {
            var hint=t("view.restore");
            int d=font.width(hint)/2+8;
            g.fill(width/2-d,5,width/2+d,23,0xe016272f);
            g.drawCenteredString(font,hint,width/2,10,MINT);
        }
        super.render(g,mouseX,mouseY,pt);
    }
    private boolean inside(double x,double y) {
        return !tray && view!=null && minecraft.isWindowActive() && view.inside(x,y);
    }
    private void move(double x,double y) {
        var r=vm.display();
        if (r==null || tray || !minecraft.isWindowActive()) return;
        if (view!=null) { mx=view.mapX(x); my=view.mapY(y); }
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
    @Override public void mouseMoved(double x,double y) { if (inside(x,y) && mask==0) move(x,y); }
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
        if (!minecraft.isWindowActive() || localKeys.contains(code)) return true;
        if (code==GLFW_KEY_F9 || (tray && code==GLFW_KEY_ESCAPE)) {
            localKeys.add(code); toggleTray(); return true;
        }
        if (tray) return true;
        if (code==GLFW_KEY_F7) {
            localKeys.add(code); toggleBar(); return true;
        }
        int key=sym(code); var link=vm.display();
        if (key!=0 && link!=null && held.add(key)) link.key(key,true);
        return true;
    }
    @Override public boolean keyReleased(int code,int scan,int mods) {
        localKeys.remove(code);
        int key=sym(code); var link=vm.display();
        if (held.remove(key) && link!=null) link.key(key,false);
        return true;
    }
    @Override public boolean charTyped(char c,int mods) { return true; }
    private void releaseGuest() {
        var link=vm.display();
        if (link!=null) {
            for (int key:held) link.key(key,false);
            if (mask!=0) link.pointer(mx,my,0);
        }
        held.clear(); mask=0;
    }
    @Override public void removed() {
        hostCursor(false);
        releaseGuest();
        localKeys.clear();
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
            case GLFW_KEY_PRINT_SCREEN -> 0xff61; case GLFW_KEY_MENU -> 0xff67;
            case GLFW_KEY_KP_EQUAL -> 0xffbd;
            case GLFW_KEY_KP_ENTER -> 0xff8d; case GLFW_KEY_KP_ADD -> 0xffab;
            case GLFW_KEY_KP_SUBTRACT -> 0xffad; case GLFW_KEY_KP_MULTIPLY -> 0xffaa;
            case GLFW_KEY_KP_DECIMAL -> 0xffae; case GLFW_KEY_KP_DIVIDE -> 0xffaf;
            default -> 0;
        };
    }
}
