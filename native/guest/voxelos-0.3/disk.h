// Primary IDE master, LBA28 PIO. No write commands.
static u8 sector[512];
static u32 first_data,clusters,spc,cluster[10],length[10];
static char names[10][13],lines[10][31];
static int files;
static const char *disk_status;
static u16 le16(int i){return sector[i]|sector[i+1]<<8;}
static u32 le32(int i){return le16(i)|((u32)le16(i+2)<<16);}
static int read_sector(u32 lba){
    if(lba>=0x10000000)return 0;
    out8(0x1f6,0xe0|(lba>>24));
    for(int i=0;i<4;i++)in8(0x3f6);
    out8(0x1f2,1);out8(0x1f3,lba);out8(0x1f4,lba>>8);out8(0x1f5,lba>>16);
    out8(0x1f7,0x20);
    for(int i=0;i<100000;i++){
        u8 s=in8(0x1f7);
        if(!s || s==255)return 0;
        if(s&128)continue;
        if(s&33)return 0;
        if(s&8){
            for(int j=0;j<512;j+=2){
                u16 word=in16(0x1f0);
                sector[j]=word;sector[j+1]=word>>8;
            }
            return 1;
        }
    }
    return 0;
}
static void preview(void){
    dirty=1;zero(lines,sizeof(lines));
    int n=selected;
    if(!length[n])return;
    if(cluster[n]<2 || cluster[n]>=clusters+2 ||
        !read_sector(first_data+(cluster[n]-2)*spc))return;
    int x=0,y=0;
    for(u32 i=0;i<512 && i<length[n] && y<10;i++){
        u8 c=sector[i];
        if(c=='\r')continue;
        if(c=='\n'){y++;x=0;continue;}
        lines[y][x++]=c>=32 && c<127?c:'.';
        if(x==30){y++;x=0;}
    }
}
static void mount(void){
    files=selected=0;disk_status="No IDE master detected";
    if(!read_sector(0))return;
    disk_status="No FAT16 volume - disk left untouched";
    u32 base=0;
    if(le16(510)!=0xaa55)return;
    if(le16(11)!=512 || !(sector[0]==0xeb || sector[0]==0xe9)){
        for(int i=446;i<510;i+=16){
            u8 type=sector[i+4];
            if(type==4 || type==6 || type==14){base=le32(i+8);break;}
        }
        if(!base || !read_sector(base))return;
    }
    if(le16(510)!=0xaa55 || le16(11)!=512)return;
    spc=sector[13];
    u32 total=le16(19)?le16(19):le32(32);
    u32 count=le16(17),reserved=le16(14),fat=le16(22),copies=sector[16];
    if(!spc || (spc&(spc-1)) || !count || count>4096 || !reserved || !fat ||
        !copies || copies>2 || total>0x10000000-base)return;
    u32 root=base+reserved+copies*fat;
    first_data=root+(count+15)/16;
    if(first_data>=base+total)return;
    clusters=(base+total-first_data)/spc;
    if(clusters<4085 || clusters>=65525 || clusters+2>fat*256)return;
    disk_status="FAT16  /  Root  /  Text preview";
    for(u32 n=0;n<count && files<10;n++){
        if(n%16==0 && !read_sector(root+n/16))break;
        int p=(n%16)*32;
        if(!sector[p])break;
        if(sector[p]==229 || (sector[p+11]&0x18))continue;
        int k=0;
        for(int i=0;i<11;i++){
            char c=sector[p+i];
            if(c==' ')continue;
            if(i==8)names[files][k++]='.';
            names[files][k++]=c;
        }
        names[files][k]=0;
        cluster[files]=le16(p+26);length[files]=le32(p+28);files++;
    }
    if(files)preview();
}
static void disk_ui(void){
    text(165,112,disk_status,MUTED);
    for(int i=0;i<files;i++){
        if(i==selected)rect(158,135+i*20,175,20,0xcde8ff);
        text(166,137+i*20,names[i],WHITE);
    }
    if(files){
        for(int i=0;i<10;i++)text(357,137+i*20,lines[i],WHITE);
        int x=number(165,346,length[selected],GREEN);
        text(x,346," bytes",MUTED);
    }
    text(165,383,"Read only  /  First 10 files  /  Up or Down",GOLD);
}
