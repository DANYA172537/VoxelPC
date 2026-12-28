/* VoxelOS 0.4. Freestanding i386, QEMU pc chipset. */
typedef unsigned char u8;
typedef unsigned short u16;
typedef unsigned int u32;
#define IN(name,t,s) static inline t name(u16 p){t v;asm volatile("in" s " %1,%0":"=a"(v):"Nd"(p));return v;}
#define OUT(name,t,s) static inline void name(u16 p,t v){asm volatile("out" s " %0,%1"::"a"(v),"Nd"(p));}
IN(in8,u8,"b") IN(in16,u16,"w") IN(in32,u32,"l")
OUT(out8,u8,"b") OUT(out16,u16,"w") OUT(out32,u32,"l")
static void copy(void *dst,const void *src,u32 n){
    u32 words=n>>2,tail=n&3;
    asm volatile("cld;rep movsl":"+D"(dst),"+S"(src),"+c"(words)::"memory");
    asm volatile("rep movsb":"+D"(dst),"+S"(src),"+c"(tail)::"memory");
}
static void zero(void *dst,u32 n){
    asm volatile("cld;rep stosb":"+D"(dst),"+c"(n):"a"(0):"memory");
}
static u32 pci(u32 slot,u32 reg){
    out32(0xcf8,0x80000000|(slot<<11)|reg);
    return in32(0xcfc);
}
static void enable(u32 slot){
    u16 command=pci(slot,4);
    out16(0xcfc,command|6);
}
static int dirty=1,app,selected,mx=320,my=240;
static volatile u32 ticks;
static u32 *fb,*canvas=(u32*)0x200000;
static int dx,dy;
static void vga(int reg,int value){out16(0x1ce,reg);out16(0x1cf,value);}
static void rect(int x,int y,int w,int h,u32 color){
    x+=dx;y+=dy;
    if(x<0 || y<0) return;
    for(int j=y;j<y+h && j<480;j++)
        for(int i=x;i<x+w && i<640;i++) canvas[j*640+i]=color;
}
static void text(int x,int y,const char *s,u32 color){
    x+=dx;y+=dy;
    if(x<0 || y<0 || y>464)return;
    for(;*s && x<633;s++,x+=8){
        const u8 *font=(u8*)0x5000+16*(u8)*s;
        for(int j=0;j<16;j++) for(int i=0;i<8;i++)
            if(font[j]&(128>>i)) canvas[640*(y+j)+x+i]=color;
    }
}
static int number(int x,int y,u32 n,u32 color){
    char s[12];int i=11;s[i]=0;
    do {s[--i]='0'+n%10;n/=10;} while(n);
    text(x,y,s+i,color);return x+8*(11-i);
}
#define WHITE 0x142440
#define MUTED 0x425876
#define GREEN 0x006853
#define BLUE 0x182f49
#define GOLD 0x905107
#include "disk.h"
#include "net.h"

#include "storage.h"
static const char *titles[]={"Start","Files","Network","Notes","Calc","Paint"};
static int menu,menu_focus=1,drag,gx,gy,opened,shift,ctrl,ext,caps;
static int xs[]={0,108,108,108,108,108},ys[]={0,39,39,39,39,39},maximized[6];
#define full (maximized[app])
#define wx (xs[app])
#define wy (ys[app])
#define DOCK 176
#define START_X 140
#define START_Y 142
static int in(int x,int y,int l,int t,int w,int h){return x>=l && y>=t && x<l+w && y<t+h;}
static int inside(int x,int y,int w,int h){return in(mx,my,x,y,w,h);}
static int ox(void){return full?0:wx;}
static int oy(void){return full?0:wy;}
static int width(void){return full?640:480;}
static int local_x(void){return mx-(full?80:wx);}
static int local_y(void){return my-(full?39:wy);}
static void roundbox(int,int,int,int,u32);
static void wallpaper(void);
static void center(int x,int y,int w,const char *s,u32 c){
    int i=0;while(s[i])i++;
    text(x+(w-i*8)/2,y,s,c);
}
#include "apps.h"
static void release_drag(void){stroke=drag=0;}
static void open(int i){
    dirty=1;release_drag();
    if(!i){menu=!menu;menu_focus=app?app:1;return;}
    menu=0;app=i;opened|=1<<i;
    if(i==1)mount();
}
static void minimize(void){app=menu=0;release_drag();dirty=1;}
static void switch_app(void){
    for(int i=1;i<=5;i++){
        int next=(app+i-1)%5+1;
        if(opened&(1<<next)){open(next);return;}
    }
}
static void toggle_theme(void){
    theme^=1;wallpaper();change(STYLE);
}
static void click(void){
    if(my>=432){
        if(inside(DOCK,432,288,48)){
            int i=(mx-DOCK)/48;
            if(i && app==i && !menu)minimize();else open(i);
        }else if(mx>=499)open(2);
        else if(mx<132)open(0);
        else menu=0;
        return;
    }
    if(menu){
        if(inside(START_X+16,START_Y+49,328,156)){
            int i=1+(mx-START_X-16)/110+3*((my-START_Y-49)/78);
            if(i==6)toggle_theme();else open(i);
        }else menu=0;
        return;
    }
    if(!app || !inside(ox(),oy(),width(),full?432:355)){
        if(inside(8,10,88,400))open(1+(my-10)/80);
        return;
    }
    if(my<oy()+38){
        int edge=ox()+width()-mx;
        if(edge<=40){opened&=~(1<<app);minimize();}
        else if(edge<=80)full=!full;
        else if(edge<=120)minimize();
        else if(!full){drag=1;gx=mx-wx;gy=my-wy;}
        return;
    }
    int x=local_x(),y=local_y();
    if(app==1 && files && in(x,y,14,67,198,200)){
        int index=(y-67)/20;
        if(index<files){selected=index;preview();}
    }else if(app==2 && in(x,y,21,262,430,48))ping();
    else if(app==3)notes_click(x,y);
    else if(app==4)calc_click(x,y);
    else if(app==5)art_click(x,y);
}
static void keyboard(u8 key){
    static const char keys[]="\0\0331234567890-=\b\tqwertyuiop[]\n\0asdfghjkl;'\x60\0\\zxcvbnm,./\0*\0 ";
    static const char shifted[]="\0\033!@#$%^&*()_+\b\tQWERTYUIOP{}\n\0ASDFGHJKL:\"~\0|ZXCVBNM<>?\0*\0 ";
    if(key==224){ext=1;return;}
    int code=(key&127)+(ext?256:0),up=key&128;ext=0;
    if(code==42 || code==54){
        int bit=code==42?1:2;
        if(up)shift&=~bit;else shift|=bit;
        return;
    }
    if((code&255)==29){ctrl=!up;return;}
    if(up)return;
    if(code==58){caps=!caps;return;}
    if(code>=59 && code<=64){open(code-59);return;}
    if(code==1){if(menu)menu=0;else minimize();dirty=1;return;}
    if(ctrl && code==15){switch_app();return;}
    if(menu){
        if(code==28 || code==0x11c || code==57){
            if(menu_focus==6)toggle_theme();else open(menu_focus);
        }
        if(code==0x14b)menu_focus=(menu_focus+4)%6+1;
        if(code==0x14d || code==15)menu_focus=menu_focus%6+1;
        if(code==0x148 || code==0x150)menu_focus=(menu_focus+2)%6+1;
        dirty=1;return;
    }
    if(ctrl){
        if(code==31 && (app==3 || app==5))save(app==3?NOTES:ART);
        if(code==44 && app==5)undo();
        return;
    }
    if(app==1 && files && (code==0x148 || code==0x150)){
        selected=(selected+files+(code==0x148?-1:1))%files;preview();
    }
    if(app==2 && (code==28 || code==0x11c)){ping();return;}
    char c=0;
    if(code<(int)sizeof(keys)){
        c=shift?shifted[code]:keys[code];
        if(caps && keys[code]>='a' && keys[code]<='z')c=shift?keys[code]:shifted[code];
    }
    if(code==0x11c)c='\n';
    if(code==0x135)c='/';
    if(code>=71 && code<=83)c="789-456+1230."[code-71];
    if(app==3)notes_key(code,c);
    if(app==4)calculate(c);
    if(app==5){
        if(c>='1' && c<='4'){radius=c-'1';dirty=1;}
        if(c=='[' || c==']'){ink=(ink+(c=='['?15:1))%16;dirty=1;}
    }
}
static void wait_input(void){for(int i=0;i<100000 && (in8(0x64)&2);i++);}
static void mouse_init(void){
    wait_input();out8(0x64,0xa8);
    wait_input();out8(0x64,0xd4);
    wait_input();out8(0x60,0xf4);
    for(int i=0;i<100000;i++) if(in8(0x64)&1){in8(0x60);break;}
}
static void inputs(void){
    static u8 pkt[3],idx,buttons;
    for(int i=0;i<128;i++){
        u8 status=in8(0x64);
        if(!(status&1))break;
        u8 c=in8(0x60);
        if(!(status&32)){keyboard(c);continue;}
        if(!idx && !(c&8))continue;
        pkt[idx++]=c;
        if(idx<3)continue;
        idx=0;
        mx+=pkt[1]-((pkt[0]&16)?256:0);
        my-=pkt[2]-((pkt[0]&32)?256:0);
        mx=mx<0?0:mx>639?639:mx;
        my=my<0?0:my>479?479:my;
        int left=pkt[0]&1,right=pkt[0]&2;
        int start=!buttons && (left || right);
        int paint_area=app==5 && !menu && in(local_x(),local_y(),24,90,432,216);
        if(!(buttons&1) && left)click();
        if(!left)drag=0;
        if(drag){
            wx=mx-gx;wy=my-gy;
            wx=wx<0?0:wx>160?160:wx;
            wy=wy<0?0:wy>77?77:wy;
        }
        if(app==5 && !menu && !drag && ((start && paint_area)||stroke))
            paint_line(local_x(),local_y(),left,right);
        buttons=left|right;dirty=1;
    }
}
#include "desktop.h"
static u32 idt[512];
static void __attribute__((interrupt,target("general-regs-only"))) clock_irq(void *context){
    ticks++;
    out8(0x20,0x20);
}
static void timer_init(void){
    // BIOS PIC: IRQ0 is vector 8. Sample input and NIC on each timer wakeup.
    u32 handler=(u32)clock_irq;
    idt[16]=(handler&65535)|(8<<16);
    idt[17]=(handler&0xffff0000)|0x8e00;
    struct __attribute__((packed)) {u16 limit;u32 base;} table={sizeof(idt)-1,(u32)idt};
    asm volatile("lidt %0"::"m"(table):"memory");
    out8(0x21,0xfe);out8(0xa1,0xff);
    out8(0x43,0x34);out8(0x40,11932&255);out8(0x40,11932>>8);
}
__attribute__((section(".entry"),noreturn)) void start(void){
    int nic=-1;
    for(int i=0;i<32;i++){
        u32 id=pci(i,0);
        if(id==0x11111234){enable(i);fb=(u32*)(pci(i,16)&~15u);}
        if(id==0x100e8086)nic=i; // VoxelPC attaches LAN after optional NAT.
    }
    if(!fb)for(;;)asm volatile("hlt");
    vga(4,0);vga(1,640);vga(2,480);vga(3,32);vga(4,0x41);
    timer_init();
    mouse_init();
    load_all();
    wallpaper();
    if(nic>=0)net_init(nic);
    for(;;){
        inputs();net_poll();autosave();
        if(pressed && (int)(ticks-released_at)>=0){pressed=0;dirty=1;}
        clock_update();
        if(dirty){draw();dirty=0;}
        asm volatile("sti; hlt; cli":::"memory");
    }
}
