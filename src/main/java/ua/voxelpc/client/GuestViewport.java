package ua.voxelpc.client;

/** One transform for both texture projection and pointer input. GUI units
 * need not correspond to a whole number of physical pixels after a resize. */
record GuestViewport(int guestWidth, int guestHeight, double left, double top,
                     double width, double height) {
    static GuestViewport fit(int guestW, int guestH, int guiW, int guiH,
                             int pixelsW, int pixelsH, int bar, boolean integer) {
        double guiPerX = (double) guiW / pixelsW;
        double guiPerY = (double) guiH / pixelsH;
        int inset = Math.min(pixelsH - 1, (int) Math.ceil(bar / guiPerY));
        int room = pixelsH - inset;
        double scale = Math.min((double) pixelsW / guestW, (double) room / guestH);
        // Below 1:1 retain the entire guest, including its menu and taskbar.
        if (integer && scale >= 1) scale = Math.floor(scale);
        int w = Math.max(1, (int) Math.round(guestW * scale));
        int h = Math.max(1, (int) Math.round(guestH * scale));
        return new GuestViewport(guestW, guestH, ((pixelsW - w) / 2) * guiPerX,
                (inset + (room - h) / 2) * guiPerY, w * guiPerX, h * guiPerY);
    }

    boolean inside(double x, double y) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    int mapX(double x) { return project(x, left, width, guestWidth); }
    int mapY(double y) { return project(y, top, height, guestHeight); }

    private static int project(double point, double start, double size, int limit) {
        return Math.max(0, Math.min(limit - 1, (int) ((point - start) * limit / size)));
    }
}
