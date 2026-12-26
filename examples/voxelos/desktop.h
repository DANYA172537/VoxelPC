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
static void wallpaper(void){
    for(int x=0;x<640;x++){
        int edge[9];
        for(int i=0;i<9;i++){
            int d=x-380-i*27;
            edge[i]=60+i*40+d*d/(410+i*35)+(x-320)*(i-4)/14;
        }
        for(int y=0;y<432;y++){
            u32 color=blend(0x0a225f,0x54bfff,(x+y)/4);
            for(int i=0;i<9;i++){
                int v=y-edge[i];
                if(v<0)continue;
                u32 light=blend(0xb1fcff,0x176ef9,i*28);
                u32 deep=blend(0x164be7,0x061743,i*25);
                color=blend(light,deep,v*5);
                if(v==0)color=blend(light,0xffffff,90);
            }
            int z=430-y-(x-90)*(x-90)/720;
            if(z<0)color=blend(0x70dcff,0x133ab4,-z*2);
            background[640*y+x]=color;
        }
    }
}
static void roundbox(int x,int y,int w,int h,u32 c){
    rect(x+5,y,w-10,h,c);rect(x+2,y+1,w-4,h-2,c);
    rect(x+1,y+2,w-2,h-4,c);rect(x,y+5,w,h-10,c);
}
static void icon(int i,int x,int y){
    if(!i){
        for(int j=0;j<4;j++)rect(x+13*(j%2),y+13*(j/2),11,11,0x0875e4+j*0x000900);
    }else if(i==1){
        rect(x,y+2,10,6,0xed9d13);rect(x,y+5,24,15,0xf5ab21);
        rect(x+3,y+7,18,10,0xfff9dd);rect(x,y+10,24,12,0xffcc42);
        rect(x,y+10,24,2,0xffec86);
    }else if(i==2){
        rect(x,y+1,24,17,0x113b78);rect(x+2,y+3,20,13,0x48c6ff);
        rect(x+9,y+18,6,3,0x345689);rect(x+5,y+21,14,2,0x345689);
        rect(x+13,y+9,6,4,0xdaffff);rect(x+5,y+6,6,4,0xffffff);
    }else{
        rect(x+2,y,20,24,0x2082cf);rect(x+4,y+3,16,19,0xfaffff);
        for(int j=0;j<3;j++)rect(x+6,y+7+4*j,12,1,0x51a3c9);
        for(int j=0;j<4;j++)rect(x+5+j*4,y,2,5,0x164481);
    }
}
static void window(void){
    int x=ox(),y=oy(),w=width(),h=full?432:355,r=x+w;
    if(!full)roundbox(x,y+4,w,h,0x122e68);
    roundbox(x,y,w,h,0xf8fbff);
    roundbox(x,y,w,38,0xe2ebf7);
    rect(x,y+30,w,8,0xe2ebf7);
    icon(app,x+12,y+7);text(x+48,y+11,titles[app],WHITE);
    if(inside(r-120,y,120,38)){
        int slot=(mx-r+120)/40;
        roundbox(r-119+40*slot,y+2,37,33,slot==2?0xffb0b6:0xc8dcee);
    }
    rect(r-105,y+20,11,1,WHITE);
    rect(r-65,y+13,11,11,WHITE);rect(r-64,y+14,9,9,0xe2ebf7);
    text(r-24,y+10,"X",WHITE);
    dx=(full?80:x)-144;dy=(full?39:y)-68;
    if(app==1)disk_ui();
    else if(app==2)net_ui();
    else{
        text(165,122,"Quick note  /  Clears on shutdown",MUTED);
        for(int i=0;i<8;i++){
            rect(165,178+i*25,430,1,0xe0e9f5);
            text(165,160+i*25,note[i],WHITE);
        }
        rect(165+col*8,175+row*25,8,2,0x1876d0);
    }
    dx=dy=0;
}
static void draw(void){
    copy(canvas,background,640*432*4);
    for(int i=1;i<=3;i++){
        int y=12+(i-1)*88;
        if(!app && !menu && inside(8,y,88,88))roundbox(10,y+2,84,76,0x28589c);
        icon(i,40,y+14);
        int x=i==2?24:32;
        text(x+1,y+48,titles[i],BLUE);text(x,y+47,titles[i],0xffffff);
    }
    if(app)window();
    if(menu){
        roundbox(140,209,360,214,0x243952);
        roundbox(140,206,360,214,0xf4f8ff);
        text(166,227,"Pinned",WHITE);text(393,227,"VoxelOS 0.3",MUTED);
        for(int i=1;i<=3;i++){
            int x=164+(i-1)*104;
            if(inside(x,267,104,80))roundbox(x,267,104,80,0xdceaff);
            icon(i,x+40,277);text(x+(i==2?24:32),312,titles[i],WHITE);
        }
        rect(141,362,358,1,0xd4e1f1);
        text(164,381,"F1 Start   F2 Files   F3 LAN   F4 Notes",MUTED);
    }
    rect(0,432,640,48,0xe0edfc);rect(0,432,640,1,0xffffff);
    for(int i=0;i<4;i++){
        int x=224+i*48;
        if(inside(x,432,48,48) || (i?app==i:menu))roundbox(x+3,436,42,40,0xffffff);
        icon(i,x+12,443);
        if(opened&(1<<i))rect(x+16,473,16,3,app==i?0x0076da:0x8499ae);
    }
    text(15,449,"VoxelOS",MUTED);
    rect(507,453,8,8,ip?0x0ca879:0x8799b1);
    text(523,449,ip?"LAN":"OFF",WHITE);text(580,449,clockface,WHITE);
    for(int j=0;j<15;j++){rect(mx,my+j,j/2+2,1,0);rect(mx+1,my+j,j/2,1,0xffffff);}
    copy(fb,canvas,640*480*4);
}
