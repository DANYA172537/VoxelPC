package ua.voxelpc.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class PowerScreen extends Panel {
    private final boolean other;
    private boolean confirm;
    private String status="shutHint";
    PowerScreen(VirtualPC vm, boolean other) { super(vm); this.other=other; }
    private void resume() { minecraft.setScreen(other?null:new DisplayScreen(vm)); }
    @Override protected void init() {
        super.init();
        button(x+12,y+61,137,20,t("acpi"),TEAL,()->{ vm.powerButton(); status="acpiSent"; });
        button(x+153,y+61,137,20,t("eject"),BLUE,()->{ vm.eject(); status="ejected"; });
        button(x+12,y+85,137,20,Component.literal("Ctrl + Alt + Del"),BLUE,()->{
            var link=vm.display(); if (link!=null) {
                link.key(0xffe3,true); link.key(0xffe9,true); link.key(0xffff,true);
                link.key(0xffff,false); link.key(0xffe9,false); link.key(0xffe3,false);
            }
            resume();
        }).active=!other;
        button(x+153,y+85,137,20,t("folder"),BLUE,()->openFolder(vm.home));
        button(x+12,y+125,137,20,t(confirm?"confirm":"force"),confirm?ORANGE:BLUE,()->{
            if (confirm) { vm.shutdown(); status="wait"; }
            else { confirm=true; status="warning"; rebuildWidgets(); }
        });
        button(x+153,y+125,137,20,t("cancel"),BLUE,()->{confirm=false;status="shutHint";rebuildWidgets();});
        button(x+12,y+181,137,20,t("exit"),BLUE,this::onClose);
        button(x+153,y+181,137,20,t("resume"),TEAL,this::resume).active=!other;
    }
    @Override public void tick() {
        super.tick();
        if (!vm.active()) minecraft.setScreen(other || !Workstation.nearby(vm)?null:new SetupScreen(vm));
    }
    @Override public void render(GuiGraphics g,int mx,int my,float pt) {
        panel(g,t("power"),ORANGE);
        text(g,t(other?"busy":"actions"),12,40,280,MINT);
        text(g,t("emergency"),12,112,280,MUTED);
        text(g,t(status),12,157,280,confirm?ORANGE:LIGHT);
        super.render(g,mx,my,pt);
    }
}
