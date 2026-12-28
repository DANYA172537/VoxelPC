package ua.voxelpc.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Presets only alter the in-memory configuration. Actual changes are saved on Start PC. */
final class PresetsScreen extends Panel {
    private final SetupScreen parent;

    PresetsScreen(SetupScreen parent) { super(parent.vm); this.parent=parent; }

    @Override protected void init() {
        super.init();
        for (int i=0;i<BootMenu.PROFILES.size();i++) {
            var profile=BootMenu.PROFILES.get(i);
            Component title=profile.voxelOS()?Component.literal(profile.label()):t(profile.label());
            addRenderableWidget(new Card(y+34+i*30,profile,title))
                    .active=!profile.voxelOS() || parent.voxelOS()!=0;
        }
        button(x+12,y+181,W-24,20,t("cancel"),BLUE,this::onClose);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void tick() {
        if (!Workstation.nearby(vm)) minecraft.setScreen(null);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float pt) {
        panel(g,t("profiles"),MINT);
        text(g,t("profile_note"),12,156,W-24,MINT);
        text(g,t("profile_safe"),12,167,W-24,MUTED);
        super.render(g,mx,my,pt);
    }

    private final class Card extends Button {
        private final Component title;
        private final BootMenu.Profile profile;
        Card(int top,BootMenu.Profile p,Component title) {
            super(PresetsScreen.this.x+12,top,W-24,27,title.copy().append(" "+p.specs()),
                    b->{ parent.applyProfile(p); onClose(); },DEFAULT_NARRATION);
            this.title=title;
            this.profile=p;
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float tick) {
            int left=getX(), top=getY(), right=left+getWidth();
            boolean hover=isHoveredOrFocused() && active;
            g.fill(left,top,right,top+27,hover?TEAL:BLUE);
            g.fill(left,top,left+3,top+27,active?(profile.voxelOS()?ORANGE:MINT):MUTED);
            g.drawString(font,title,left+9,top+4,active?CREAM:MUTED,false);
            g.drawString(font,profile.specs(),left+9,top+15,hover?LIGHT:MUTED,false);
            if (active) g.drawString(font,">",right-12,top+9,MINT,false);
        }
    }
}
