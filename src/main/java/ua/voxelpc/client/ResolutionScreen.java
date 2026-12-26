package ua.voxelpc.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

final class ResolutionScreen extends Panel {
    private final SetupScreen parent;
    private EditBox horizontal, vertical;
    private Button apply;

    ResolutionScreen(SetupScreen parent) { super(parent.vm); this.parent=parent; }

    private EditBox field(int dx,String key,String value) {
        EditBox box=new EditBox(font,x+dx,y+127,123,18,t(key));
        box.setMaxLength(4);
        box.setFilter(s->s.matches("[0-9]{0,4}"));
        box.setValue(value);
        return addRenderableWidget(box);
    }
    private static int number(EditBox box) {
        return box.getValue().isEmpty()?0:Integer.parseInt(box.getValue());
    }
    private void validateSize() {
        apply.active=VirtualPC.validResolution(number(horizontal),number(vertical));
    }
    private void preset(int col,int row,String ratio,int w,int h) {
        button(x+12+col*141,y+39+row*23,137,19,Component.literal(ratio+"   "+w+" x "+h),BLUE,()->{
            horizontal.setValue(""+w);
            vertical.setValue(""+h);
        });
    }
    @Override protected void init() {
        super.init();
        preset(0,0,"16:9",1280,720); preset(1,0,"16:9",1920,1080);
        preset(0,1,"16:10",1280,800); preset(1,1,"4:3",1024,768);
        preset(0,2,"1:1",1024,1024); preset(1,2,"9:16",720,1280);
        horizontal=field(14,"width",horizontal==null?""+parent.resX:horizontal.getValue());
        vertical=field(165,"height",vertical==null?""+parent.resY:vertical.getValue());
        button(x+12,y+181,137,20,t("cancel"),BLUE,this::onClose);
        apply=button(x+153,y+181,137,20,t("apply"),ORANGE,()->{
            parent.resX=number(horizontal); parent.resY=number(vertical); onClose();
        });
        horizontal.setResponder(s->validateSize());
        vertical.setResponder(s->validateSize());
        validateSize();
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void tick() {
        if (!Workstation.nearby(vm)) minecraft.setScreen(null);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float pt) {
        panel(g,t("resolution"),MINT);
        text(g,t("width"),14,114,123,MUTED);
        text(g,t("height"),165,114,123,MUTED);
        label(g,"x",148,132,LIGHT);
        text(g,t("limits"),12,152,278,apply.active?MUTED:ORANGE);
        text(g,t("edid"),12,165,278,MUTED);
        super.render(g,mx,my,pt);
    }
}
