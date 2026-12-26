// Legacy descriptor rings for QEMU's 82540EM.
typedef struct {u32 addr,high;u16 len,checksum;u8 status,error;u16 special;} Rx;
typedef struct {u32 addr,high;u16 len;u8 cso,cmd,status,css;u16 special;} Tx;
static volatile Rx rx[16] __attribute__((aligned(128)));
static volatile Tx tx[16] __attribute__((aligned(128)));
static u8 pages[16][2048],outgoing[16][600],frame[600],mac[6];
static volatile u32 *nic;
static u32 ri,ti,ip,offer,server,deadline,target,received,xid;
static const char *state="No E1000 - enable network or join LAN";
#define REG(off) nic[(off)/4]
static u16 be16(const u8 *p){return p[0]*256+p[1];}
static u32 be32(const u8 *p){return ((u32)be16(p)<<16)|be16(p+2);}
static void put16(u8 *p,u16 v){p[0]=v>>8;p[1]=v;}
static void put32(u8 *p,u32 v){put16(p,v>>16);put16(p+2,v);}
static u16 checksum(u8 *p,int n){
    u32 sum=0;
    while(n>=2){sum+=be16(p);p+=2;n-=2;}
    if(n)sum+=*p<<8;
    while(sum>>16)sum=(sum>>16)+(sum&65535);
    return ~sum;
}
static void send_frame(u32 n){
    if(!(tx[ti].status&1))return;
    copy(frame+6,mac,6);
    copy(outgoing[ti],frame,n);
    tx[ti].len=n;tx[ti].cmd=11;tx[ti].status=0;
    asm volatile("":::"memory");
    ti=(ti+1)%16; REG(0x3818)=ti;
}
static void begin_frame(const u8 *dest,u16 type){
    zero(frame,sizeof(frame));
    if(dest)copy(frame,dest,6);
    else for(int i=0;i<6;i++)frame[i]=255;
    put16(frame+12,type);
}
static void ipv4(u32 dst,int proto,int len){
    frame[14]=69;put16(frame+16,20+len);
    frame[22]=64;frame[23]=proto;
    put32(frame+26,ip);put32(frame+30,dst);
    put16(frame+24,checksum(frame+14,20));
}
static void dhcp(void){
    begin_frame(0,0x800);
    ipv4(~0u,17,308);
    put16(frame+34,68);put16(frame+36,67);put16(frame+38,308);
    frame[42]=1;frame[43]=1;frame[44]=6;
    put32(frame+46,xid);frame[52]=128;copy(frame+70,mac,6);
    put32(frame+278,0x63825363);
    frame[282]=53;frame[283]=1;frame[284]=offer?3:1;
    int i=285;
    if(offer){
        frame[i++]=50;frame[i++]=4;put32(frame+i,offer);i+=4;
        frame[i++]=54;frame[i++]=4;put32(frame+i,server);i+=4;
    }
    frame[i]=255;
    send_frame(342);deadline=ticks+300;
}
static void arp(const u8 *to,u32 who){
    begin_frame(to,0x806);
    put16(frame+14,1);put16(frame+16,0x800);
    frame[18]=6;frame[19]=4;put16(frame+20,to?2:1);
    copy(frame+22,mac,6);put32(frame+28,ip);
    if(to)copy(frame+32,to,6);
    put32(frame+38,who);send_frame(60);
}
static void ping(void){
    if(!ip)return;
    target=(ip&0xffffff00)|(ip%256==10?11:10);
    state="Looking for peer...";deadline=ticks+400;dirty=1;
    arp(0,target);
}
static void packet(u8 *p,int n){
    if(n<42)return;
    received++;if(app==2)dirty=1;
    if(be16(p+12)==0x806 && ip && be32(p+38)==ip){
        u32 from=be32(p+28);
        if(be16(p+20)==1)arp(p+6,from);
        else if(target && from==target && be16(p+20)==2){
            begin_frame(p+6,0x800);ipv4(from,1,32);
            frame[34]=8;put32(frame+38,xid);put16(frame+36,checksum(frame+34,32));
            send_frame(66);state="Echo sent...";
        }
        return;
    }
    if(be16(p+12)!=0x800 || p[14]!=69)return;
    int size=be16(p+16);
    if(size<28 || size>n-14 || (be16(p+20)&0x3fff))return;
    if(!ip && p[23]==17 && be16(p+36)==68 && n>=285 && be32(p+46)==xid){
        int kind=0;
        for(int i=282;i<n;){
            int k=p[i++];
            if(k==255 || i==n)break;
            if(!k)continue;
            int len=p[i++];if(i+len>n)return;
            if(k==53 && len==1)kind=p[i];
            if(k==54 && len==4)server=be32(p+i);
            i+=len;
        }
        if(kind==2){offer=be32(p+58);dhcp();}
        if(kind==5 && offer && offer==be32(p+58)){
            ip=offer;state="IPv4 address assigned";dirty=1;
        }
        if(kind==6)offer=0;
    }else if(ip && p[23]==1 && be32(p+30)==ip && size<=586){
        if(p[34]==8){
            begin_frame(p+6,0x800);ipv4(be32(p+26),1,size-20);
            copy(frame+34,p+34,size-20);frame[34]=0;put16(frame+36,0);
            put16(frame+36,checksum(frame+34,size-20));send_frame(14+size);
        }else if(!p[34] && target && be32(p+26)==target && be32(p+38)==xid){
            state="Echo reply received";target=0;dirty=1;
        }
    }
}
static void net_init(int slot){
    enable(slot);nic=(volatile u32*)(pci(slot,16)&~15u);
    if(!nic)return;
    REG(0xd8)=~0u;REG(0)|=64;
    for(int i=0;i<6;i++)mac[i]=REG(0x5400+(i/4)*4)>>(8*(i%4));
    xid=be32(mac+2)^0x564f5802;
    for(int i=0;i<16;i++){
        rx[i].addr=(u32)pages[i];tx[i].addr=(u32)outgoing[i];tx[i].status=1;
    }
    REG(0x2800)=(u32)rx;REG(0x2804)=0;REG(0x2808)=sizeof(rx);REG(0x2810)=0;REG(0x2818)=15;
    REG(0x3800)=(u32)tx;REG(0x3804)=0;REG(0x3808)=sizeof(tx);REG(0x3810)=0;REG(0x3818)=0;
    REG(0x100)=0x04008002;REG(0x400)=0x4010a;
    state="Waiting for DHCP...";
}
static void net_poll(void){
    if(!nic)return;
    for(int i=0;i<16 && (rx[ri].status&1);i++){
        if((rx[ri].status&2) && !rx[ri].error && rx[ri].len<=2048)packet(pages[ri],rx[ri].len);
        rx[ri].status=0;REG(0x2818)=ri;ri=(ri+1)%16;
    }
    if((int)(ticks-deadline)>=0){
        if(!ip)dhcp();
        else if(target){target=0;state="Peer did not answer";dirty=1;}
    }
}
static void net_ui(void){
    text(165,131,state,ip?GREEN:GOLD);
    if(!nic)return;
    text(165,175,"MAC",MUTED);
    const char *hex="0123456789ABCDEF";
    for(int i=0;i<6;i++){
        char s[]={hex[mac[i]>>4],hex[mac[i]&15],i<5?':':0,0};
        text(240+i*24,175,s,WHITE);
    }
    text(165,207,"IPv4",MUTED);int x=240;
    for(int i=3;i>=0;i--){
        x=number(x,207,(ip>>(i*8))&255,WHITE);
        if(i){text(x,207,".",WHITE);x+=8;}
    }
    text(165,239,"Packets",MUTED);number(240,239,received,WHITE);
    if(ip){
        rect(165,330,430,48,0xcde8ff);
        text(181,346,(ip&255)==10?"Enter  /  Ping LAN peer .11":"Enter  /  Ping LAN peer .10",WHITE);
    }
}
