// Cached blue ribbons, painted once at startup. All coordinates are physical pixels.
static u32 *background=(u32*)0x400000;
static char clockface[]="00:00";
static int rtc(int reg){
    out8(0x70,reg);
    int value=in8(0x71);
    return 10*(value>>4)+(value&15);
}
static void clock_update(void){
    static u32 next;
    if((int)(ticks-next)<0)return;
    next=ticks+100;
    int h=rtc(4),m=rtc(2);
    if(h>23 || m>59)return;
    if(clockface[4]!='0'+m%10 || clockface[3]!='0'+m/10)dirty=1;
    clockface[0]='0'+h/10;clockface[1]='0'+h%10;
    clockface[3]='0'+m/10;clockface[4]='0'+m%10;
}
static u32 blend(u32 a,u32 b,int t){
    if(t>255)t=255;
    return ((((a&0xff00ff)*(256-t)+(b&0xff00ff)*t)>>8)&0xff00ff)|
        ((((a&0xff00)*(256-t)+(b&0xff00)*t)>>8)&0xff00);
}
// Integer landscape. Both wallpapers are cached once, not drawn each frame.
static int ridge(int x,const u16 *height){
    return (height[x>>5]*(32-x%32)+height[1+(x>>5)]*(x%32))/32;
}
static void wallpaper(void){
    static const u16 far[]={181,155,143,161,144,160,153,169,182,172,191,179,202,187,204,177,155,143,112,136,143};
    static const u16 near[]={143,166,163,184,202,195,186,203,210,225,221,237,223,216,225,214,195,179,182,159,152};
    static const u16 front[]={178,196,212,229,231,239,250,258,268,252,255,269,265,269,259,252,243,241,227,210,209};
    u32 seed=12345;
    for(int y=0;y<432;y++)for(int x=0;x<640;x++){
        seed=seed*1664525u+1013904223u;
        int star=seed>>21;
        int d=(x-403)*(x-403)+(y-132)*(y-132);
        u32 color;
        if(y<261){
            color=blend(theme?0x061439:0x293663,theme?0x5565a0:0xf28c85,y*256/166);
            if(y>166)color=blend(theme?0x5565a0:0xf28c85,theme?0x8fcae3:0xffdc93,(y-166)*3);
            if(d<15400)color=blend(color,theme?0xade7ff:0xffd599,128-d/121);
            if(star<2 && y<121)color=0xffeada;
            if(d<1936 && (!theme || (x-419)*(x-419)+(y-119)*(y-119)>1590))
                color=theme?0xe1fcff:0xffefd0;
            if(y>=ridge(x,far))color=blend(theme?0x384d87:0x9c567d,theme?0x729cca:0xf9aaa0,y-107);
            if(y>=ridge(x,near))color=blend(theme?0x24335d:0x503b71,theme?0x6389b5:0xc37692,y-125);
        }else{
            int k=y-261;
            color=blend(theme?0x446da3:0xc688a9,theme?0x0a1a42:0x303661,k*2);
            int p=x-403+((y*137+y*y*17)%49)-24;
            if(k%4<2 && absi(p)<60+k/4)color=blend(color,theme?0x8bd6ff:0xffc996,200-k);
            else if(star<38)color=blend(color,0xfff7e2,26);
        }
        if(y>=ridge(x,front) && y<=268+(x<320?320-x:x-320)/13)
            color=theme?0x16294e:0x332e5a;
        background[y*640+x]=color;
    }
    // Pixel pines and their rocky banks frame the lake.
    for(int x=0;x<640;x++){
        int dist=x<360?x:640-x;
        int bank=306+dist*dist/550+dist/8;
        if(x>=360)bank+=17;
        if(bank<432){
            for(int y=bank;y<432;y++)background[640*y+x]=theme?0x07162e:0x182242;
            if(x%11)continue;
            seed=seed*1664525u+1013904223u;
            int h=20+(seed>>26)+(x<80 || x>570?32:0);
            for(int k=0;k<=h+8 && bank-h+k<432;k++){
                int w=(k/16)*2+(k%16)/3;
                for(int a=x-w;a<=x+w;a++)if(a>=0 && a<640)
                    background[640*(bank-h+k)+a]=theme?0x07162e:0x182242;
            }
        }
    }
}
static void roundbox(int x,int y,int w,int h,u32 c){
    rect(x+5,y,w-10,h,c);rect(x+2,y+1,w-4,h-2,c);
    rect(x+1,y+2,w-2,h-4,c);rect(x,y+5,w,h-10,c);
}
static void icon(int i,int x,int y){
    if(!i){
        roundbox(x,y,24,24,0x1859b1);
        for(int a=0;a<7;a++){
            rect(x+4+a/2,y+6+a,4,1,0x95ffe7);
            rect(x+16-a/2,y+6+a,4,1,0xffffff);
        }
        rect(x+7,y+13,10,3,0xd9fffb);rect(x+9,y+16,6,2,0xd9fffb);
    }else if(i==1){
        rect(x,y+2,10,6,0xed9d13);rect(x,y+5,24,15,0xf5ab21);
        rect(x+3,y+7,18,10,0xfff9dd);rect(x,y+10,24,12,0xffcc42);
        rect(x,y+10,24,2,0xffec86);
    }else if(i==2){
        roundbox(x,y+1,24,17,0x113b78);rect(x+2,y+3,20,13,0x48c6ff);
        rect(x+9,y+18,6,3,0x345689);rect(x+5,y+21,14,2,0x345689);
        rect(x+13,y+9,6,4,0xdaffff);rect(x+5,y+6,6,4,0xffffff);
    }else if(i==3){
        rect(x+2,y,20,24,0x2082cf);rect(x+4,y+3,16,19,0xfaffff);
        for(int j=0;j<3;j++)rect(x+6,y+7+4*j,12,1,0x51a3c9);
        for(int j=0;j<4;j++)rect(x+5+j*4,y,2,5,0x164481);
    }else if(i==4){
        roundbox(x+2,y,20,24,0x234862);rect(x+5,y+4,14,5,0x62e7cc);
        for(int j=0;j<6;j++)rect(x+5+5*(j%3),y+12+5*(j/3),4,3,j==5?0xff927a:0xe0f0ff);
    }else if(i==5){
        roundbox(x,y+1,24,22,0x833486);
        for(int j=0;j<4;j++)rect(x+3+j*5,y+5,4,14,palette[5+j*2]);
        for(int j=0;j<14;j++)rect(x+5+j,y+18-j,4,3,0xffffff);
    }else{
        roundbox(x,y,24,24,theme?0xffb650:0x3a477e);
        roundbox(x+5,y+5,14,14,0xffffca);
        if(!theme)roundbox(x+9,y+2,13,13,0x3a477e);
    }
}
static void window(void){
    int x=ox(),y=oy(),w=width(),h=full?432:355,r=x+w;
    if(!full)roundbox(x,y+4,w,h,0x132345);
    roundbox(x,y,w,h,0xf8fbff);
    roundbox(x,y,w,38,0xe2ebf7);rect(x,y+30,w,8,0xe2ebf7);
    icon(app,x+12,y+7);text(x+48,y+11,titles[app],WHITE);
    if(!menu && inside(r-120,y,120,38)){
        int slot=(mx-r+120)/40;
        roundbox(r-119+40*slot,y+2,37,33,slot==2?0xffb0b6:0xc8dcee);
    }
    rect(r-105,y+20,11,1,WHITE);
    rect(r-65,y+13,11,11,WHITE);rect(r-64,y+14,9,9,0xe2ebf7);
    text(r-24,y+10,"X",WHITE);
    dx=full?80:x;dy=full?39:y;
    if(app<=2){
        dx-=144;dy-=68;
        if(app==1)disk_ui();else net_ui();
    }else if(app==3)notes_ui();
    else if(app==4)calc_ui();
    else art_ui();
    dx=dy=0;
}
static void launcher(void){
    int x=START_X,y=START_Y;
    roundbox(x,y+4,360,276,0x101837);roundbox(x,y,360,276,0xf5f9fe);
    icon(0,x+19,y+13);text(x+53,y+17,"VoxelOS 0.4",WHITE);
    text(x+244,y+17,storage?"Local disk":"RAM mode",MUTED);
    for(int i=1;i<=6;i++){
        int l=x+16+(i-1)%3*110,t=y+49+(i-1)/3*78;
        roundbox(l,t,106,74,inside(l,t,110,78)?0xc8e4ff:i==menu_focus?0xdceafd:0xeaf1fa);
        icon(i,l+41,t+11);
        center(l,t+44,106,i==6?(theme?"Day sky":"Night sky"):titles[i],WHITE);
        if(i<6){char key[]={'F','0'+i+1,0};text(l+6,t+4,key,MUTED);}
    }
    rect(x+16,y+216,328,1,0xd5e0ee);
    text(x+20,y+228,"Arrows + Enter    Open an app",WHITE);
    text(x+20,y+250,"Ctrl+Tab          Switch windows",MUTED);
}
static void draw(void){
    copy(canvas,background,640*432*4);
    for(int i=1;i<=5;i++){
        int y=10+(i-1)*80;
        if(!menu && inside(8,y,88,80))roundbox(10,y+1,84,75,0x28589c);
        roundbox(32,y+7,40,40,0xe8f2ff);
        icon(i,40,y+15);
        center(9,y+52,88,titles[i],0x101c34);center(8,y+51,88,titles[i],0xffffff);
    }
    if(app)window();
    if(menu)launcher();
    // Pixel (0,440) also identifies relative PS/2 input to VoxelPC's RFB client.
    rect(0,432,640,48,0xe0edfc);rect(0,432,640,1,0xffffff);
    for(int i=0;i<6;i++){
        int x=DOCK+i*48;
        if(inside(x,432,48,48) || (i?app==i:menu))roundbox(x+3,436,42,40,0xffffff);
        icon(i,x+12,443);
        if(opened&(1<<i))rect(x+16,473,16,3,app==i?0x0076da:0x8499ae);
    }
    text(15,442,"VoxelOS 0.4",WHITE);
    text(15,458,storage?"Local disk":"RAM mode",MUTED);
    rect(507,453,8,8,ip?0x0ca879:0x8799b1);
    text(523,449,ip?"LAN":"OFF",WHITE);text(580,449,clockface,WHITE);
    for(int j=0;j<15;j++){rect(mx,my+j,j/2+2,1,0);rect(mx+1,my+j,j/2,1,0xffffff);}
    copy(fb,canvas,640*480*4);
}
