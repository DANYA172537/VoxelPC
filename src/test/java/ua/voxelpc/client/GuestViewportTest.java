package ua.voxelpc.client;

public final class GuestViewportTest {
    public static void main(String[] args) {
        int count=0;
        for (int[] window:new int[][]{{1120,660},{1365,767},{1920,1080},{3840,2160},{721,963},{320,240}})
            for (int[] guest:new int[][]{{640,480},{1280,720},{1920,1080},{4096,512},{320,200}})
                for (int gui=1;gui<=4;gui++)
                    for (int bar:new int[]{0,23})
                        for (boolean pixel:new boolean[]{false,true}) {
                            int pw=window[0], ph=window[1], gw=guest[0], gh=guest[1];
                            int w=(pw+gui-1)/gui, h=(ph+gui-1)/gui;
                            var view=GuestViewport.fit(gw,gh,w,h,pw,ph,bar,pixel);
                            double renderedW=view.width()*pw/w, renderedH=view.height()*ph/h;
                            double availableH=ph-Math.ceil((double)bar*ph/h);
                            double scale=Math.min((double)pw/gw,availableH/gh);
                            if (pixel && scale>=1) scale=Math.floor(scale);
                            if (Math.abs(renderedW-scale*gw)>0.50001 || Math.abs(renderedH-scale*gh)>0.50001)
                                throw new AssertionError("Wrong rendered size "+view);
                            if (view.top()<bar-1e-6 || view.left()<0 ||
                                view.top()+view.height()>h+1e-6 || view.left()+view.width()>w+1e-6)
                                throw new AssertionError("Out of bounds "+view);
                            if (!view.inside(view.left(),view.top()) ||
                                view.inside(view.left()+view.width(),view.top()) ||
                                view.inside(view.left(),view.top()+view.height()) ||
                                view.mapX(-1)!=0 || view.mapY(-1)!=0 ||
                                view.mapX(w+1)!=gw-1 || view.mapY(h+1)!=gh-1)
                                throw new AssertionError("Edge mapping "+view);
                            for (int x=0;x<gw;x++)
                                if (view.mapX(view.left()+(x+0.5)*view.width()/gw)!=x)
                                    throw new AssertionError("Column "+x+" in "+view);
                            for (int y=0;y<gh;y++)
                                if (view.mapY(view.top()+(y+0.5)*view.height()/gh)!=y)
                                    throw new AssertionError("Row "+y+" in "+view);
                            count++;
                        }
        System.out.println("PASS display scaling and pointer mapping, "+count+" layouts");
    }
}
