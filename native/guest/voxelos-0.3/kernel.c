/* VoxelOS 0.2. Freestanding i386, QEMU pc chipset. */
typedef unsigned char u8;
typedef unsigned short u16;
typedef unsigned int u32;
#define IN(name,t,s) static inline t name(u16 p){t v;asm volatile("in" s " %1,%0":"=a"(v):"Nd"(p));return v;}
#define OUT(name,t,s) static inline void name(u16 p,t v){asm volatile("out" s " %0,%1"::"a"(v),"Nd"(p));}
IN(in8,u8,"b") IN(in16,u16,"w") IN(in32,u32,"l")
OUT(out8,u8,"b") OUT(out16,u16,"w") OUT(out32,u32,"l")
static void copy(void *dst,const void *src,u32 n){
    asm volatile("cld;rep movsb":"+D"(dst),"+S"(src),"+c"(n)::"memory");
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

static char note[8][49];
static int row,col,shift,ext;
static const char *titles[]={"Start","Files","Network","Notes"};
static int menu,wx=84,wy=39,full,drag,gx,gy,opened;
static int inside(int x,int y,int w,int h){return mx>=x && my>=y && mx<x+w && my<y+h;}
static int ox(void){return full?0:wx;}
static int oy(void){return full?0:wy;}
static int width(void){return full?640:480;}
static void open(int i){
    dirty=1;drag=0;
    if(!i){menu=!menu;return;}
    menu=0;app=i;opened|=1<<i;
    if(i==1) mount();
}
static void click(void){
    if(my>=432){
        if(inside(224,432,192,48)){
            int i=(mx-224)/48;
            if(i && app==i && !menu)app=0;else open(i);
        }else if(mx>=503)open(2);
        return;
    }
    if(menu){
        menu=0;
        if(inside(164,267,312,80))open(1+(mx-164)/104);
        return;
    }
    if(!app || !inside(ox(),oy(),width(),full?432:355)){
        if(inside(8,12,88,264))open(1+(my-12)/88);
        return;
    }
    if(my<oy()+38){
        int edge=ox()+width()-mx;
        if(edge<=40){opened&=~(1<<app);app=0;}
        else if(edge<=80)full=!full;
        else if(edge<=120)app=0;
        else if(!full){drag=1;gx=mx-wx;gy=my-wy;}
        return;
    }
    int x=mx-(full?80:wx)+144,y=my-(full?39:wy)+68;
    if(app==1 && files && y>=135 && y<335 && x<356 && x>=158){
        int index=(y-135)/20;
        if(index<files) {selected=index; preview();}
    } else if(app==2 && x>=165 && x<595 && y>=330 && y<378) ping();
}
static void keyboard(u8 key){
    static const char keys[]="\0\0331234567890-=\b\tqwertyuiop[]\n\0asdfghjkl;'`\0\\zxcvbnm,./\0*\0 ";
    if(key==224){ext=1;return;}
    if(ext){
        ext=0;
        if(app==1 && files && (key==72 || key==80)){
            selected=(selected+files+(key==72?-1:1))%files;preview();
        }
        return;
    }
    if(key==42 || key==54 || key==170 || key==182){shift=!(key&128);return;}
    if(key&128) return;
    if(key>=59 && key<=62){open(key-59);return;}
    if(key==1){if(menu)menu=0;else app=0;drag=0;dirty=1;return;}
    if(menu)return;
    if(app==2 && key==28){ping();return;}
    if(app!=3 || key>=sizeof(keys))return;
    char c=keys[key];
    if(c=='\b'){
        if(col)note[row][--col]=0;
        else if(row){row--;while(note[row][col])col++;}
    }else if(c=='\n'){if(row<7){row++;col=0;}}
    else if(c>=32 && col<48){
        if(shift && c>='a' && c<='z') c-=32;
        note[row][col++]=c;
    }
    dirty=1;
}
static void wait_input(void){for(int i=0;i<100000 && (in8(0x64)&2);i++);}
static void mouse_init(void){
    wait_input();out8(0x64,0xa8);
    wait_input();out8(0x64,0xd4);
    wait_input();out8(0x60,0xf4);
    for(int i=0;i<100000;i++) if(in8(0x64)&1){in8(0x60);break;}
}
static void inputs(void){
    static u8 pkt[3],idx,left;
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
        if(!left && (pkt[0]&1))click();
        if(!(pkt[0]&1))drag=0;
        if(drag){
            wx=mx-gx;wy=my-gy;
            wx=wx<0?0:wx>160?160:wx;
            wy=wy<0?0:wy>77?77:wy;
        }
        left=pkt[0]&1;dirty=1;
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
    wallpaper();
    if(nic>=0)net_init(nic);
    for(;;){
        inputs();net_poll();
        clock_update();
        if(dirty){draw();dirty=0;}
        asm volatile("sti; hlt; cli":::"memory");
    }
}
