package ua.voxelpc.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Operations continue off the render thread, even after closing the screen. */
final class DiskScreen extends Panel {
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("dd.MM.yyyy   HH:mm:ss");
    private final SetupScreen parent;
    private final DiskStore store;
    private List<DiskStore.Entry> copies=List.of();
    private int index;
    private long size;
    private boolean busy, confirm, failed;
    private String selected;
    private Button save, restore, prev, next;
    DiskScreen(SetupScreen parent) {
        super(parent.vm);
        this.parent=parent;
        store=vm.backups;
    }
    private String human(long n) {
        return n>=1073741824L ? String.format(Locale.ROOT,"%.2f GiB",n/1073741824.0)
            : String.format(Locale.ROOT,"%.1f MiB",n/1048576.0);
    }
    private void move(int by) {
        if(copies.size()<2 || busy) return;
        index=Math.floorMod(index+by,copies.size());
        selected=copies.get(index).id();
        confirm=false;
        update();
    }
    private void update() {
        prev.active=next.active=!busy && copies.size()>1;
        save.active=!busy && !failed && !store.interrupted() && Files.isRegularFile(vm.disk,LinkOption.NOFOLLOW_LINKS);
        restore.active=!busy && !failed && !copies.isEmpty();
        restore.setMessage(t(confirm?"copy.confirm":"copy.restore"));
    }
    private void refresh() {
        busy=store.busy();
        failed=false;
        if(!busy) try {
            size=store.size();
            copies=store.list();
            index=0;
            for(int i=0;i<copies.size();i++) if(copies.get(i).id().equals(selected)) index=i;
        } catch(IOException ex) { failed=true; copies=List.of(); }
        update();
    }
    private void action(boolean load) {
        if(load && !confirm) { confirm=true; update(); return; }
        confirm=false;
        selected=null;
        if(load) store.restore(copies.get(index)); else store.create();
        refresh();
    }
    @Override protected void init() {
        super.init();
        prev=button(x+12,y+90,21,22,Component.literal("<"),BLUE,()->move(-1));
        next=button(x+269,y+90,21,22,Component.literal(">"),BLUE,()->move(1));
        save=button(x+12,y+121,135,21,t("copy.save"),TEAL,()->action(false));
        restore=button(x+152,y+121,138,21,t("copy.restore"),ORANGE,()->action(true));
        button(x+12,y+181,92,19,t("exit"),BLUE,this::onClose);
        button(x+108,y+181,182,19,t("folder"),BLUE,()->openFolder(vm.home));
        refresh();
    }
    @Override public void tick() {
        if(!Workstation.nearby(vm)) { minecraft.setScreen(null); return; }
        if(busy!=store.busy()) refresh();
    }
    @Override public void onClose() {
        if(confirm) { confirm=false; update(); return; }
        minecraft.setScreen(parent);
    }
    @Override public boolean mouseScrolled(double mx,double my,double dy) {
        if(dy!=0) move(dy>0?-1:1);
        return true;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float pt) {
        panel(g,t("drives"),MINT);
        text(g,t("copy.current"),12,38,165,MINT);
        String used=human(size);
        label(g,used,290-font.width(used),38,CREAM);
        text(g,t("copy.scope"),12,52,278,MUTED);
        g.fill(x+12,y+67,x+290,y+68,BLUE);
        text(g,t("copy.history"),12,75,204,MINT);
        String count=(copies.isEmpty()?0:index+1)+" / "+copies.size();
        label(g,count,290-font.width(count),75,MUTED);
        g.fill(x+37,y+90,x+265,y+112,0xff101e25);
        if(copies.isEmpty()) text(g,t("copy.none"),45,97,211,MUTED);
        else {
            var item=copies.get(index);
            String date=TIME.format(Instant.ofEpochMilli(item.time()).atZone(ZoneId.systemDefault()));
            label(g,date,43,97,CREAM);
            if(item.auto()) label(g,"AUTO",158,97,ORANGE);
            String bytes=human(item.bytes());
            label(g,bytes,258-font.width(bytes),97,MINT);
        }
        g.fill(x+12,y+148,x+290,y+175,0xff101e25);
        if(busy) {
            text(g,t("copy.working"),18,152,225,LIGHT);
            int percent=store.progress();
            label(g,percent+"%",256,152,MINT);
            g.fill(x+18,y+166,x+284,y+169,BLUE);
            g.fill(x+18,y+166,x+18+266*percent/100,y+169,MINT);
        } else {
            boolean error=failed || store.status().equals("failed");
            boolean retry=store.interrupted();
            String key=confirm?"confirm_hint":error?"failed":retry?"retry":
                !save.active?"empty":store.status().isEmpty()?"hint":store.status();
            text(g,t("copy."+key),18,152,266,confirm||retry||error?ORANGE:MINT);
            text(g,t("copy."+(confirm?"cancel":error?"space":"auto")),18,164,266,MUTED);
        }
        super.render(g,mx,my,pt);
    }
}
