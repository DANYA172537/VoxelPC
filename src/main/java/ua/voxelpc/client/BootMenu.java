package ua.voxelpc.client;

import java.util.List;
import java.util.Locale;

/** Boot menu model, independent of the current GUI scale or the user's locale. */
final class BootMenu {
    private BootMenu() {}

    // Persist the index, not the value, for backwards compatibility with settings.properties.
    static final int[] RAM = {128,256,512,1024,2048,3072,4096,6144,8192};
    record Profile(String label, int ram, int cores, int width, int height, boolean uefi, boolean voxelOS) {
        String specs() {
            return cores+" vCPU / "+RAM[ram]+" MiB / "+width+"×"+height+
                    " / "+(uefi?"UEFI":"BIOS")+" / TCG";
        }
    }
    static final List<Profile> PROFILES=List.of(
            new Profile("VoxelOS",0,1,640,480,false,true),
            new Profile("profile_legacy",2,1,1024,768,false,false),
            new Profile("profile_linux",4,2,1280,720,false,false),
            new Profile("profile_uefi",6,2,1600,900,true,false));

    record Item(int index, String name, String kind, String size) {}

    static List<Item> match(List<Item> source, String query) {
        String key=query.strip().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) return source;
        return source.stream().filter(i->i.name.toLowerCase(Locale.ROOT).contains(key)
                || i.kind.toLowerCase(Locale.ROOT).contains(key)).toList();
    }

    static String size(long bytes) {
        if (bytes<1024) return bytes+" B";
        if (bytes<(1L<<20)) return ((bytes+1023)/1024)+" KiB";
        if (bytes<(1L<<30)) return String.format(Locale.ROOT,"%.1f MiB",bytes/1048576.0);
        return String.format(Locale.ROOT,"%.1f GiB",bytes/1073741824.0);
    }

    /** Keep the active row in view. The last page always fills the viewport if possible. */
    static int offset(int offset,int cursor,int rows,int count) {
        int requested=Math.max(cursor-rows+1,Math.min(offset,cursor));
        return Math.max(0,Math.min(requested,count-rows));
    }
}
