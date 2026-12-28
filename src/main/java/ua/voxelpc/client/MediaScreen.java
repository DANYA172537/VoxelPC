package ua.voxelpc.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import static org.lwjgl.glfw.GLFW.*;

/** Search the local media folder without starting or mounting a disk. */
final class MediaScreen extends Panel {
    private static final int TOP=62, ROW=20;
    private final SetupScreen parent;
    private final List<Entry> entries=new ArrayList<>();
    private List<BootMenu.Item> all=List.of(), matches=List.of();
    private EditBox search;
    private Button previous, next, apply;
    private int wide, tall, cursor, offset;

    private boolean openerDown;
    MediaScreen(SetupScreen parent,boolean openerDown) {
        super(parent.vm);
        this.parent=parent;
        this.openerDown=openerDown;
    }

    @Override protected void init() {
        String query=search==null?"":search.getValue();
        int keep=selection();
        // Fit a compact window at GUI scale 320x240 and expand the list on larger displays.
        wide=Math.min(506,width-18);
        int rows=Math.max(1,Math.min(14,(height-TOP-77)/ROW));
        tall=TOP+rows*ROW+60;
        x=(width-wide)/2; y=(height-tall)/2;
        entries.clear();
        search=new EditBox(font,x+13,y+36,wide-142,17,t("search"));
        search.setMaxLength(128);
        search.setSuggestion(t("search").getString());
        search.setValue(query);
        addRenderableWidget(search);
        button(x+wide-123,y+35,111,19,t("refresh"),BLUE,this::reload);
        for (int i=0;i<rows;i++) entries.add(addRenderableWidget(new Entry(i)));
        int bottom=y+tall-31;
        button(x+12,bottom,64,19,t("cancel"),BLUE,this::onClose);
        previous=button(x+80,bottom,22,19,Component.literal("<"),BLUE,()->move(-entries.size()));
        next=button(x+105,bottom,22,19,Component.literal(">"),BLUE,()->move(entries.size()));
        button(x+131,bottom,wide-209,19,t("images"),BLUE,()->openFolder(vm.media))
                .setTooltip(Tooltip.create(t("formats")));
        apply=button(x+wide-74,bottom,62,19,t("select_media"),ORANGE,()->choose(cursor));
        search.setResponder(value->filter(value,selection()));
        collect(keep);
        setInitialFocus(search);
    }

    private void reload() {
        // File ordering may change on refresh. Resolve the old image by its name.
        int old=selection();
        String keep=old==0?null:parent.images().get(old-1).getFileName().toString();
        parent.scan();
        int selected=old==0?0:parent.selected();
        var paths=parent.images();
        if (keep!=null) for (int i=0;i<paths.size();i++) {
            if (paths.get(i).getFileName().toString().equals(keep)) selected=i+1;
        }
        collect(selected);
        setFocused(search);
    }

    private void collect(int keep) {
        var items=new ArrayList<BootMenu.Item>();
        items.add(new BootMenu.Item(0,t("system").getString(),"HDD",""));
        var paths=parent.images();
        for(int i=0;i<paths.size();i++) {
            Path file=paths.get(i);
            try {
                var kind=VirtualPC.type(file);
                if (kind==null) continue;
                String badge=kind==VirtualPC.Boot.FLOPPY?"FLP":kind.name();
                items.add(new BootMenu.Item(i+1,file.getFileName().toString(),badge,BootMenu.size(Files.size(file))));
            } catch(IOException ignored) {
                // The player can move or rename files while this screen is open.
            }
        }
        all=items;
        filter(search.getValue(),keep);
    }

    private int selection() {
        return cursor>=0 && cursor<matches.size()?matches.get(cursor).index():parent.selected();
    }
    private void filter(String query,int keep) {
        search.setSuggestion(query.isEmpty()?t("search").getString():null);
        matches=BootMenu.match(all,query);
        cursor=0;
        for (int i=0;i<matches.size();i++) if (matches.get(i).index()==keep) { cursor=i; break; }
        offset=0;
        updateList();
    }
    private void move(int delta) {
        if (matches.isEmpty()) return;
        cursor=Math.max(0,Math.min(cursor+delta,matches.size()-1));
        updateList();
    }
    private void updateList() {
        offset=BootMenu.offset(offset,cursor,entries.size(),matches.size());
        for(int i=0;i<entries.size();i++) {
            Entry row=entries.get(i);
            row.active=row.visible=offset+i<matches.size();
            if (row.visible) {
                var item=matches.get(offset+i);
                var name=Component.literal(item.name());
                row.setMessage(name);
                row.setTooltip(font.width(name)>row.getWidth()-106?Tooltip.create(name):null);
            }
        }
        previous.active=cursor>0;
        next.active=cursor+1<matches.size();
        apply.active=!matches.isEmpty();
    }
    private void choose(int i) {
        if (i<0 || i>=matches.size()) return;
        int index=matches.get(i).index();
        if (index>0 && !Files.isRegularFile(parent.images().get(index-1),java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            reload();
            return;
        }
        parent.select(index);
        onClose();
    }
    @Override public boolean charTyped(char value,int mods) {
        // The opening M key can generate a character after the screen has changed.
        return openerDown || super.charTyped(value,mods);
    }
    @Override public boolean keyReleased(int key,int scan,int mods) {
        if (key==GLFW_KEY_M) openerDown=false;
        return super.keyReleased(key,scan,mods);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key!=GLFW_KEY_M) openerDown=false;
        switch(key) {
            case GLFW_KEY_F5 -> reload();
            case GLFW_KEY_DOWN -> move(1);
            case GLFW_KEY_UP -> move(-1);
            case GLFW_KEY_PAGE_DOWN -> move(entries.size());
            case GLFW_KEY_PAGE_UP -> move(-entries.size());
            case GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> {
                if (getFocused()!=search && getFocused()!=null) return super.keyPressed(key,scan,mods);
                choose(cursor);
            }
            default -> { return super.keyPressed(key,scan,mods); }
        }
        setFocused(search);
        return true;
    }
    @Override public boolean mouseScrolled(double mx,double my,double delta) {
        if (mx>=x && mx<x+wide && my>=y && my<y+tall && delta!=0) {
            int old=offset;
            offset=Math.max(0,Math.min(offset+(delta>0?-1:1),matches.size()-entries.size()));
            move(offset-old);
            return true;
        }
        return super.mouseScrolled(mx,my,delta);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void tick() {
        if (!Workstation.nearby(vm)) minecraft.setScreen(null);
        else search.tick();
    }
    @Override public void render(GuiGraphics g,int mx,int my,float pt) {
        renderBackground(g);
        g.fill(x-2,y-2,x+wide+2,y+tall+2,0xff0a141b);
        g.fill(x,y,x+wide,y+tall,CREAM);
        g.fill(x+4,y+4,x+wide-4,y+tall-4,DARK);
        g.fill(x+4,y+4,x+wide-4,y+28,BLUE);
        g.fill(x+12,y+11,x+15,y+21,MINT);
        text(g,t("browse"),21,12,wide-131,CREAM);
        String count=(matches.isEmpty()?0:cursor+1)+" / "+matches.size();
        label(g,count,wide-12-font.width(count),12,MINT);
        int listHeight=entries.size()*ROW;
        if (matches.isEmpty()) text(g,t("empty"),18,TOP+8,wide-36,MUTED);
        if (matches.size()>entries.size()) {
            int thumb=Math.max(8,listHeight*entries.size()/matches.size());
            int top=y+TOP+offset*(listHeight-thumb)/(matches.size()-entries.size());
            g.fill(x+wide-11,y+TOP,x+wide-8,y+TOP+listHeight,BLUE);
            g.fill(x+wide-11,top,x+wide-8,top+thumb,MINT);
        }
        text(g,t("media_keys"),12,tall-48,wide-24,MUTED);
        super.render(g,mx,my,pt);
    }

    private final class Entry extends Button {
        private final int slot;
        Entry(int slot) {
            super(MediaScreen.this.x+12,MediaScreen.this.y+TOP+ROW*slot,wide-28,ROW-1,Component.empty(),
                    b->choose(offset+slot),DEFAULT_NARRATION);
            this.slot=slot;
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float tick) {
            int n=offset+slot;
            var item=matches.get(n);
            int left=getX(), top=getY(), right=left+getWidth();
            boolean activeRow=n==cursor;
            g.fill(left,top,right,top+ROW-1,activeRow?TEAL:slot%2==0?BLUE:0xff1b333e);
            if (isHoveredOrFocused()) g.fill(left,top,right,top+ROW-1,0x30ffffff);
            if (item.index()==parent.selected()) g.fill(left,top,left+3,top+ROW-1,ORANGE);
            g.drawString(font,item.kind(),left+8,top+6,MINT,false);
            String value=item.size();
            int edge=right-6-font.width(value);
            g.drawString(font,value,edge,top+6,activeRow?LIGHT:MUTED,false);
            int space=edge-left-41;
            String name=item.name();
            if (font.width(name)>space) name=font.plainSubstrByWidth(name,space-font.width("…"))+"…";
            g.drawString(font,name,left+35,top+6,LIGHT,false);
        }
    }
}
