// Application coordinates are relative to the centered 480 x 355 work area.
static int row,col;
static int line_size(int n){
    int i=0;while(i<NOTE_COLS && note[n][i])i++;
    return i;
}
static void notes_key(int key,char c){
    int len=line_size(row);
    if(key==0x148 && row)row--;
    else if(key==0x150 && row<NOTE_ROWS-1)row++;
    else if(key==0x14b){
        if(col)col--;else if(row)col=line_size(--row);
    }else if(key==0x14d){
        if(col<len)col++;else if(row<NOTE_ROWS-1){row++;col=0;}
    }else if(key==0x147)col=0;
    else if(key==0x14f)col=len;
    else if(c=='\b' || key==0x153){
        if(c=='\b' && !col){
            if(row)col=line_size(--row);
        }else{
            if(c=='\b')col--;
            if(col<len){
                for(int j=col;j<len;j++)note[row][j]=note[row][j+1];
                change(NOTES);
            }
        }
    }else if(c=='\n'){
        if(row<NOTE_ROWS-1){row++;col=0;}
    }else if(c>=32){
        if(col==NOTE_COLS && row<NOTE_ROWS-1 && !line_size(row+1)){
            row++;len=col=0;
        }
        if(len<NOTE_COLS){
            for(int j=len;j>col;j--)note[row][j]=note[row][j-1];
            note[row][col++]=c;note[row][len+1]=0;change(NOTES);
        }
    }
    if(col>line_size(row))col=line_size(row);
    dirty=1;
}
static void notes_click(int x,int y){
    if(in(x,y,372,46,91,30))save(NOTES);
    else if(in(x,y,16,86,448,234)){
        row=(y-86)/26;col=x<28?0:(x-28)/8;
        if(col>line_size(row))col=line_size(row);
    }
}
static void save_badge(int k,int x,int y){
    roundbox(x,y,91,27,records[k].fault?0xffd5ce:storage?0xcaf5e8:0xe3e9f5);
    center(x,y+6,91,save_label(k),storage?0x12544a:MUTED);
}
static void notes_ui(void){
    text(20,53,"Notebook",WHITE);
    text(112,53,storage?"Local to this PC":"Clears at shutdown",MUTED);
    save_badge(NOTES,372,47);
    roundbox(16,85,448,236,0xdce6f0);roundbox(17,86,446,234,0xffffff);
    for(int i=0;i<NOTE_ROWS;i++){
        int y=86+i*26;
        if(row==i)rect(19,y,442,25,0xf0f8ff);
        if(i<NOTE_ROWS-1)rect(24,y+25,432,1,0xe2eaf4);
        text(32,y+5,note[i],WHITE);
    }
    rect(31+col*8,90+row*26,2,18,0x096bd7);
    text(20,328,"Line",MUTED);number(65,328,row+1,WHITE);
    text(98,328,"Col",MUTED);number(132,328,col+1,WHITE);
    text(244,328,storage?"Ctrl+S saves immediately":"Click to place the cursor",MUTED);
}

// Decimal calculator. Signed values in hundredths, checked after every op.
// Use the i386 high dividend directly to avoid freestanding runtime helpers.
static int value,operand,pending,fresh=1,decimals=-1,calc_error,pressed;
static u32 released_at;
static const char pads[]="C~< /789 *456 -123 +0.  =";
static int absi(int a){return a<0?-a:a;}
static int ratio(int a,int b,int c){
    u32 hi,lo,m=absi(b),d=absi(c);
    if(!d){calc_error=1;return 0;}
    asm("mull %3":"=a"(lo),"=d"(hi):"a"((u32)absi(a)),"rm"(m):"cc");
    if(hi>=d){calc_error=2;return 0;}
    asm("divl %4":"=a"(lo),"=d"(hi):"a"(lo),"d"(hi),"rm"(d):"cc");
    if(lo>999999999u){calc_error=2;return 0;}
    return ((a<0)^(b<0)^(c<0))?-(int)lo:(int)lo;
}
static void calculate(char c){
    if(c=='\b')c='<';
    if(c=='\n')c='=';
    if(c=='c')c='C';
    if(c==' ' || !c)return;
    dirty=1;pressed=c;released_at=ticks+12;
    if(c=='C' || calc_error){
        fresh=1;decimals=-1;pending=value=operand=calc_error=0;
        if(c<'0'||c>'9')return;
    }
    if((c>='0' && c<='9') || c=='.'){
        if(fresh){value=0;fresh=0;decimals=-1;}
        if(c=='.'){if(decimals<0)decimals=0;return;}
        int n=absi(value);
        if(decimals<0){
            if(n>99999900)return;
            n=n*10+100*(c-'0');
        }else if(decimals<2){
            n+=(decimals?1:10)*(c-'0');decimals++;
        }
        value=value<0?-n:n;return;
    }
    if(c=='<'){
        if(fresh)return;
        if(decimals>0){
            int digit=decimals==1?100:10;
            value=value/digit*digit;decimals--;
        }else if(!decimals)decimals=-1;
        else value=value/1000*100;
        return;
    }
    if(c=='~'){value=-value;return;}
    if(c!='+' && c!='-' && c!='*' && c!='/' && c!='=')return;
    if(pending && !fresh){
        if(pending=='+')value=operand+value;
        if(pending=='-')value=operand-value;
        if(pending=='*')value=ratio(operand,value,100);
        if(pending=='/')value=ratio(operand,100,value);
        if(absi(value)>999999999)calc_error=2;
    }
    operand=value;pending=c=='='?0:c;
    decimals=-1;fresh=1;
}
static void calc_display(int x,int y,int v,int d,u32 color){
    int n=absi(v);
    if(v<0){text(x,y,"-",color);x+=8;}
    x=number(x,y,n/100,color);
    if(n%100 || d>=0){
        text(x,y,".",color);
        if(n%100 || d>0)number(x+8,y,n/10%10,color);
        if(n%10 || d>1)number(x+16,y,n%10,color);
    }
}
static void calc_click(int x,int y){
    if(in(x,y,20,103,440,235)){
        int i=(y-103)/47,j=(x-20)/110;
        if(i==4 && j==2)j=1;
        if((y-103)%47<42 && (x-20)%110<105)calculate(pads[5*i+j+(j==3)]);
    }
}
static void calc_ui(void){
    roundbox(20,48,435,46,0x142845);
    if(pending){
        calc_display(35,63,operand,-1,0x96bde5);
        char sym[]={pending,0};text(176,63,sym,0x6cf2d8);
    }else text(35,63,"DEC  /  2 places",0x96bde5);
    if(calc_error)text(263,63,calc_error==1?"Cannot divide by 0":"Out of range",0xffb6a8);
    else calc_display(319,63,value,decimals,0xffffff);
    for(int i=0;i<5;i++)for(int j=0;j<4;j++){
        int x=20+j*110,y=103+i*47;
        char c=pads[5*i+j+(j==3)],label[]={c,0};
        if(c==' ')continue;
        int w=(i==4&&j==1)?215:105;
        u32 bg=c=='='?0x1358b8:j==3?0xd6e6ff:i?0xe9eff7:0xd8f6ef;
        if(pressed==c || in(local_x(),local_y(),x,y,w,42))bg=c=='='?0x134789:0xaccdf0;
        roundbox(x,y,w,42,bg);
        center(x,y+13,w,c=='~'?"+ / -":c=='<'?"Back":c=='C'?"Clear":label,c=='='?0xffffff:WHITE);
    }
}

static const u32 palette[16]={
    0xffffff,0x172a48,0x5c748d,0xbaad9f,0xa44441,0xfe695b,0xfca648,0xfada58,
    0xbfe264,0x25b889,0x3ee4d2,0x64cbff,0x2560d9,0x8949d8,0xe169bc,0xffa8b7
};
static u8 history[PH][PW];
static int ink=12,radius=1,stroke,prev_x,prev_y,can_undo;
static void remember(void){copy(history,picture,sizeof(picture));can_undo=1;}
static void undo(void){
    if(!can_undo)return;
    for(int y=0;y<PH;y++)for(int x=0;x<PW;x++){
        u8 p=history[y][x];history[y][x]=picture[y][x];picture[y][x]=p;
    }
    stroke=0;change(ART);
}
static void paint_line(int x,int y,int left,int right){
    if(!in(x,y,24,90,432,216) || (!left && !right)){stroke=0;return;}
    x=(x-24)/2;y=(y-90)/2;
    if(!stroke){remember();prev_x=x;prev_y=y;stroke=1;}
    int ax=absi(x-prev_x),ay=-absi(y-prev_y),e=ax+ay;
    for(;;){
        for(int j=-radius;j<=radius;j++)for(int i=-radius;i<=radius;i++)
            if(i*i+j*j<=radius*radius && in(prev_x+i,prev_y+j,0,0,PW,PH))
                picture[prev_y+j][prev_x+i]=right?0:ink;
        if(prev_x==x && prev_y==y)break;
        int z=e*2;
        if(z>=ay){e+=ay;prev_x+=x>prev_x?1:-1;}
        if(z<=ax){e+=ax;prev_y+=y>prev_y?1:-1;}
    }
    change(ART);
}
static void art_click(int x,int y){
    if(in(x,y,20,47,336,30))ink=(x-20)/21;
    else if(in(x,y,363,47,91,30))save(ART);
    else if(in(x,y,20,313,83,32))radius=(radius+1)%4;
    else if(in(x,y,110,313,60,32))undo();
    else if(in(x,y,178,313,65,32)){remember();zero(picture,sizeof(picture));change(ART);}
}
static void art_ui(void){
    for(int i=0;i<16;i++){
        int x=20+i*21;
        if(i==ink)roundbox(x,46,21,32,WHITE);
        rect(x+2,50,17,24,palette[i]);
        if(ink==i)rect(x+4,78,13,2,0x218bc7);
    }
    save_badge(ART,363,49);
    rect(23,89,434,218,0xb6c4d2);
    for(int y=0;y<PH;y++)for(int x=0;x<PW;x++){
        int pos=640*(dy+90+y*2)+dx+24+x*2;
        u32 c=palette[picture[y][x]];
        canvas[pos]=canvas[pos+1]=canvas[pos+640]=canvas[pos+641]=c;
    }
    roundbox(20,314,83,28,0xdbeaf8);text(28,320,"Brush",WHITE);number(83,320,radius+1,WHITE);
    roundbox(110,314,60,28,0xdbeaf8);text(124,320,"Undo",can_undo?WHITE:MUTED);
    roundbox(178,314,65,28,0xffe0dc);text(190,320,"Clear",0x8a3938);
    text(270,320,"Right click to erase",MUTED);
}
