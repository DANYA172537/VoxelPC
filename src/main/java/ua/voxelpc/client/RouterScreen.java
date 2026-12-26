package ua.voxelpc.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import ua.voxelpc.Lan;

final class RouterScreen extends Panel {
    private final Lan.Panel info;
    private EditBox name,pin,subnet;
    private int page;
    private final String[] clients;
    RouterScreen(Lan.Panel info) {
        super(null);
        this.info=info;
        clients=info.clients().split("\n");
    }
    private EditBox field(int left,int size,String label,String value,boolean edit) {
        var field=new EditBox(font,x+left,y+46,size,17,Component.literal(label));
        field.setMaxLength(24); field.setValue(value); field.setEditable(edit);
        return addRenderableWidget(field);
    }
    private void send(int action) {
        int n;
        try { n=Integer.parseInt(subnet.getValue()); } catch(NumberFormatException e) { n=0; }
        Lan.action(new Lan.Action(info.pos(),action,name.getValue(),pin.getValue(),n));
        onClose();
    }
    @Override protected void init() {
        super.init();
        name=field(13,102,"SSID",info.name(),info.owner());
        pin=field(121,104,"PIN",info.pin(),true);
        subnet=field(232,56,"192.168.x.0/24",""+info.subnet(),info.owner());
        button(x+12,y+70,88,19,Component.literal("Wi-Fi"),TEAL,()->send(1));
        button(x+104,y+70,88,19,t("cable"),TEAL,()->send(2));
        button(x+196,y+70,94,19,t("apply"),ORANGE,()->send(0)).active=info.owner();
        button(x+12,y+181,85,19,t("exit"),BLUE,this::onClose);
        button(x+101,y+181,95,19,t("disconnect"),BLUE,()->send(3));
        button(x+200,y+181,90,19,Component.literal(">>>"),BLUE,()->page=(page+1)%((clients.length+3)/4)).active=clients.length>4;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float pt) {
        renderBackground(g);
        g.fill(x,y,x+W,y+H,DARK);
        label(g,"VoxelNet / 192.168."+info.subnet()+".0/24",12,11,MINT);
        label(g,"SSID",13,32,LIGHT); label(g,"PIN (4-24)",121,32,LIGHT); label(g,"1-254",232,32,LIGHT);
        text(g,t("lan.hint"),12,95,278,MUTED);
        for(int i=0;i<4 && page*4+i<clients.length;i++) {
            String s=clients[page*4+i];
            g.pose().pushPose(); g.pose().translate(x+12,y+113+i*15,0); g.pose().scale(.8f,.8f,1);
            g.drawString(font,s,0,0,MINT,false); g.pose().popPose();
        }
        super.render(g,mx,my,pt);
    }
}
