package ua.voxelpc.client;

import java.util.List;
import ua.voxelpc.client.BootMenu.Item;

public final class BootMenuTest {
    private static void check(boolean value,String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        List<Item> all=List.of(new Item(0,"HDD","HDD",""),
                new Item(1,"BootLab.img","FLP","1.4 MiB"),
                new Item(2,"Моя ОС.iso","ISO","1.3 GiB"),
                new Item(3,"VoxelOS-0.4.img","FLP","1.4 MiB"),
                new Item(4,"demo.bin","RAW","8.0 MiB"));
        check(BootMenu.match(all,"").equals(all),"Empty filter");
        check(BootMenu.match(all,"  FLp  ").equals(List.of(all.get(1),all.get(3))),"Media type");
        check(BootMenu.match(all,"моя ос").equals(List.of(all.get(2))),"Ukrainian case folding");
        check(BootMenu.match(all,"RAW").get(0).index()==4,"Index after search");
        check(BootMenu.match(all,"does not exist").isEmpty(),"Zero results");
        check(BootMenu.size(512).equals("512 B") && BootMenu.size(1474560).equals("1.4 MiB")
                && BootMenu.size(5L<<30).equals("5.0 GiB"),"Media sizes");
        check(BootMenu.offset(100,0,5,0)==0,"Emptied viewport");
        for (int rows=1;rows<=14;rows++) for (int count=1;count<100;count++) {
            int top=0;
            for (int step=0;step<2*count;step++) {
                int index=step<count?step:2*count-step-1;
                int previous=top;
                top=BootMenu.offset(top,index,rows,count);
                check(top>=0 && top<=Math.max(0,count-rows),"End of list");
                check(index>=top && index<top+rows,"Selected row visible");
                check(Math.abs(previous-top)<=1,"No list jump");
            }
        }
        int voxelProfiles=0;
        for (var p:BootMenu.PROFILES) {
            int memory=BootMenu.RAM[p.ram()];
            check(memory>=128 && memory<=4096,"RAM out of range");
            check(p.cores()>=1 && p.cores()<=VirtualPC.MAX_CPUS,"Unsupported CPU count");
            check(VirtualPC.validResolution(p.width(),p.height()),"Invalid resolution");
            if (p.voxelOS()) {
                voxelProfiles++;
                check(!p.uefi() && p.width()==640 && p.height()==480 && memory==128,"VoxelOS defaults");
            }
        }
        check(voxelProfiles==1,"VoxelOS quick setup");
        System.out.println("PASS boot image search, scrolling, file sizes and hardware presets");
    }
}
