// A tagged 1 MiB IDE primary slave dedicated to this tower's VoxelOS data.
// The boot floppy and primary IDE master are never written to. Two slots per
// object alternate so an interrupted save leaves the previous version intact.
#define NOTE_ROWS 9
#define NOTE_COLS 52
#define PW 216
#define PH 108
static char note[NOTE_ROWS][NOTE_COLS+1];
static u8 picture[PH][PW], theme;
enum { NOTES, ART, STYLE, OBJECTS };
typedef struct {
    void *data;
    u32 size, seq, pending;
    int changed, fault, retries;
} Record;
static Record records[OBJECTS]={
    {note,sizeof(note)}, {picture,sizeof(picture)}, {&theme,sizeof(theme)}
};
static int storage;
// Give QEMU's asynchronous disk backend time to finish a flush when the
// host is busy. The kernel enters storage with IF clear, with only IRQ0
// unmasked. Sleep for a timer tick after each short polling interval.
static int ata_wait(int data){
    for(int tick=0;tick<300;tick++){
        for(int i=0;i<512;i++){
            u8 s=in8(0x1f7);
            if(!s || s==255)return 0;
            if(s&128)continue;
            if(s&33)return 0;
            if(!!(s&8)==data)return 1;
        }
        asm volatile("sti; hlt; cli":::"memory");
    }
    return 0;
}
static int slave(u32 lba,int writing){
    if(lba>=2048 || (writing && (!lba || !storage)))return 0;
    u8 old=in8(0x3f6);
    if(old!=255 && (old&128) && !ata_wait(0))return 0;
    out8(0x1f6,0xf0);
    for(int i=0;i<4;i++)in8(0x3f6);
    out8(0x1f2,1);out8(0x1f3,lba);out8(0x1f4,lba>>8);out8(0x1f5,0);
    out8(0x1f7,writing?0x30:0x20);
    if(!ata_wait(1))return 0;
    for(int i=0;i<512;i+=2){
        if(writing)out16(0x1f0,le16(i));
        else{u16 v=in16(0x1f0);sector[i]=v;sector[i+1]=v>>8;}
    }
    return !writing || ata_wait(0);
}
static int flush_slave(void){
    out8(0x1f7,0xe7);
    return ata_wait(0);
}
static int has_volume(void){
    static const char id[]="VOXELDATA04";
    if(!slave(0,0))return 0;
    for(int i=0;i<512;i++)if(sector[i]!=(i<11?id[i]:0))return 0;
    return 1;
}
// Header followed by up to 63 data sectors per slot. The checksum only
// detects torn writes. Never trust restored lengths, strings or pixel indices.
static u32 slot(int k,u32 n){return 1+k*128+(n&1)*64;}
static u32 check_data(const u8 *p,u32 n,u32 seq){
    u32 s=seq;
    while(n--)s=s*33+*p++;
    return s;
}
static u32 header(int k,int i){
    if(!slave(slot(k,i),0) || le32(0)!=0x34305356 ||
       le32(4)!=records[k].size || le32(16)!=(u32)k ||
       (le32(8)&1)!=(u32)i)return 0;
    return le32(8);
}
static int load_record(int k,u32 n){
    Record *r=&records[k];
    if(!n || header(k,n&1)!=n)return 0;
    u32 expected=le32(12);
    for(u32 off=0;off<r->size;off+=512){
        if(!slave(slot(k,n)+1+off/512,0))return 0;
        copy((u8*)r->data+off,sector,r->size-off<512?r->size-off:512);
    }
    if(check_data(r->data,r->size,n)!=expected)return 0;
    r->seq=n;
    return 1;
}
static void load_all(void){
    storage=has_volume();
    if(!storage)return;
    for(int k=0;k<OBJECTS;k++){
        u32 a=header(k,0),b=header(k,1);
        if(!load_record(k,a>b?a:b) && !load_record(k,a>b?b:a))
            zero(records[k].data,records[k].size);
    }
    for(int i=0;i<NOTE_ROWS;i++){
        note[i][NOTE_COLS]=0;
        for(int j=0;j<NOTE_COLS && note[i][j];j++)
            if(note[i][j]<32 || note[i][j]>126)note[i][j]=' ';
    }
    for(int y=0;y<PH;y++)for(int x=0;x<PW;x++)picture[y][x]&=15;
    theme&=1;
}
static int write_record(int k){
    if(!has_volume())return 0;
    Record *r=&records[k];u32 n=r->seq+1;
    if(!n)return 0;
    for(u32 off=0;off<r->size;off+=512){
        zero(sector,512);
        copy(sector,(u8*)r->data+off,r->size-off<512?r->size-off:512);
        if(!slave(slot(k,n)+1+off/512,1))return 0;
    }
    if(!flush_slave())return 0;
    zero(sector,512);
    u32 h[]={0x34305356,r->size,n,check_data(r->data,r->size,n),k};
    copy(sector,h,sizeof(h));
    if(!slave(slot(k,n),1) || !flush_slave())return 0;
    r->seq=n;
    return 1;
}
static void change(int k){
    Record *r=&records[k];
    r->changed=1;r->fault=r->retries=0;r->pending=ticks+100;dirty=1;
}
static void save(int k){
    Record *r=&records[k];
    if(!storage || !r->changed)return;
    if(write_record(k)){
        r->changed=r->fault=r->retries=0;
    }else{
        r->fault=1;
        if(r->retries<4)r->retries++;
        r->pending=ticks+25*r->retries;
    }
    dirty=1;
}
static void autosave(void){
    if(!storage)return;
    for(int k=0;k<OBJECTS;k++){
        Record *r=&records[k];
        if(r->changed && r->retries<4 && (int)(ticks-r->pending)>=0)save(k);
    }
}
static const char *save_label(int k){
    Record *r=&records[k];
    if(!storage)return "RAM only";
    if(r->fault)return r->retries<4?"Retrying":"Retry";
    return r->changed?"Save now":r->seq?"Saved":"Autosave";
}
