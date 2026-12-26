// Build the VoxelPC block, item and recipe resources. Run with Node >= 18.
// The paint routines work in whole texels on the same grid as the block models.
const fs = require('node:fs');
const path = require('node:path');
const { deflateSync } = require('node:zlib');
const root = path.resolve(__dirname, '../src/main/resources');
const assets = 'assets/voxelpc/';
const data = 'data/voxelpc/';

function write(name, value) {
  const file = path.join(root, name);
  fs.mkdirSync(path.dirname(file), {recursive:true});
  fs.writeFileSync(file, value);
}
const json = (file, data) => write(file+'.json', JSON.stringify(data, null, 2)+'\n');

// Simple dependency-free RGBA PNG writer.
function u32(n) {
  const b = Buffer.alloc(4);
  b.writeUInt32BE(n >>> 0);
  return b;
}
function chunk(tag, bytes) {
  let crc = -1;
  const payload = Buffer.concat([Buffer.from(tag), bytes]);
  for (const byte of payload) {
    crc ^= byte;
    for (let i=0; i<8; i++) crc = (crc >>> 1) ^ (crc & 1 ? 0xedb88320 : 0);
  }
  return Buffer.concat([u32(bytes.length),payload,u32(~crc)]);
}
class Tile {
  constructor(w, h, bg=null) {
    this.w = w;
    this.h = h;
    this.pixels = Buffer.alloc((w*4+1)*h);
    if (bg) this.fill(0,0,w,h,bg);
  }
  dot(x,y,color) {
    if(!Number.isInteger(x) || !Number.isInteger(y) || x<0 || y<0 || x>=this.w || y>=this.h)
      throw new Error('Out-of-grid pixel ' + x+','+y);
    this.pixels.writeUInt32BE(color ? (parseInt(color,16)*256 + 255) : 0, y*(this.w*4+1)+1+x*4);
    return this;
  }
  fill(x,y,w,h,c) {
    for(let i=y; i<y+h; i++) for(let j=x; j<x+w; j++) this.dot(j,i,c);
    return this;
  }
  frame(x,y,w,h,highlight,shade,face) {
    this.fill(x,y,w,h,shade);
    this.fill(x,y,w-1,h-1,highlight);
    if(w>2 && h>2) this.fill(x+1,y+1,w-2,h-2,face);
    return this;
  }
  rune(x,y,rows,c) {
    rows.forEach((s,i)=>[...s].forEach((p,j)=>{ if(p!==' ') this.dot(x+j,y+i,c); }));
    return this;
  }
  png() {
    return Buffer.concat([
      Buffer.from([137,80,78,71,13,10,26,10]),
      chunk('IHDR',Buffer.concat([u32(this.w),u32(this.h),Buffer.from([8,6,0,0,0])])),
      chunk('IDAT',deflateSync(this.pixels,{level:9})),
      chunk('IEND',Buffer.alloc(0))
    ]);
  }
}
const ink='17202c', night='202e3b', slate='394958', steel='5f717b', silver='a1b7b2';
const shadow='8e897e', sand='bcb19d', cream='e1d5b8', warm='d3c5a8', edge='f9ebc9';
const cyan='71efcb', mint='309b94', teal='226168', rust='b74432', fire='ed7145', gold='ffbf6e';
const tiles = {};
function tile(name,w=16,h=16,bg=cream) {
  const side = Math.max(w,h);
  const t = new Tile(side,side,bg);
  tiles[name]=t;
  return t;
}
function matte(name,base,low,high) {
  const t=tile(name,16,16,base);
  let seed=4093;
  for(let i=0;i<48;i++) {
    seed=(Math.imul(seed,1664525)+1013904223) >>> 0;
    t.dot(seed>>>28, (seed>>>20)&15, seed&1 ? low : high);
  }
}
matte('case',cream,'dbcfb2','e6dabe');
matte('warm',warm,'cdbfa2','dacbaf');
matte('sand',sand,'b8aa97','c1b7a2');
matte('slate',slate,'334455','3e4e5c');
matte('rubber',night,'1c2a37','283745');
matte('orange',fire,'db623d','f07d4f');

// Four texels per model unit across the case face. Offset horizontal seams and
// stacked vents keep the drive bays legible from a few blocks away.
const tower=tile('tower_front',32,64,sand);
tower.frame(0,0,32,58,edge,shadow,cream).fill(1,1,1,55,'ebdebd');
tower.frame(3,3,26,7,shadow,edge,warm).fill(5,5,22,1,slate).fill(22,7,4,1,shadow);
tower.frame(2,12,28,7,shadow,edge,night);
tower.fill(2,21,28,1,sand).fill(2,22,28,1,edge);
tower.fill(4,25,23,6,warm).fill(4,25,17,6,slate);
tower.rune(5,26,['x   x xxx  xxx','x   x x x  x  ',' x x  xxx  x  ','  x   x    xxx'],edge);
tower.fill(21,25,2,6,teal).fill(23,25,2,6,mint).fill(25,25,2,6,fire);
tower.fill(3,34,26,1,sand);
for(let y=37;y<54;y+=3) tower.fill(13,y,15,2,shadow).fill(13,y,15,1,slate).fill(13,y+2,15,1,edge);
tower.frame(3,41,8,8,shadow,edge,night);
tower.fill(4,37,6,2,slate).fill(5,37,3,1,cyan);
tower.fill(4,51,2,2,steel).fill(7,51,2,2,steel);
const drive=tile('drive',32,16,slate);
drive.frame(0,0,26,5,steel,ink,slate).fill(2,1,18,2,ink).fill(16,1,3,1,shadow);
drive.fill(21,1,3,2,fire).fill(21,1,3,1,gold).dot(2,3,mint);
const power=tile('switch',16,16,fire);
power.frame(0,0,6,6,gold,rust,fire).fill(2,1,2,3,edge);
const side=tile('tower_side',32,32,warm);
side.frame(0,0,26,29,edge,shadow,cream);
side.fill(2,2,22,1,warm).fill(2,3,1,24,warm);
for(let i=0;i<9;i++) side.fill(4+i*2,19,1,7,shadow).fill(4+i*2,19,1,5,steel);
for(const x of [2,23]) for(const y of [2,26]) side.dot(x,y,shadow);
const top=tile('tower_top',16,16,cream);
top.frame(0,0,8,13,edge,sand,cream).fill(1,2,6,1,warm);
for(let i=0;i<3;i++) top.fill(2,8+i,4,1,i===1 ? warm : sand);
const back=tile('tower_back',16,32,steel);
back.frame(0,0,16,29,silver,slate,steel);
back.frame(2,2,8,8,slate,silver,night);
for(let x=3;x<10;x+=2) back.fill(x,3,1,6,slate);
back.fill(11,3,3,5,ink).fill(12,4,1,2,silver).fill(1,11,14,1,slate);
back.fill(2,13,4,13,slate).fill(3,14,2,2,mint).fill(3,17,2,2,fire).fill(3,20,2,4,ink);
for(let i=0;i<3;i++) back.fill(7,19+3*i,7,2,night).dot(13,20+3*i,silver);
back.fill(8,13,6,4,cream).fill(9,14,4,1,shadow).fill(9,15,2,1,shadow);

// CRT shell and controls.
const trim=tile('bezel',64,64,cream);
trim.frame(0,0,56,44,edge,shadow,cream);
trim.frame(2,2,52,36,sand,edge,shadow);
trim.frame(3,3,50,34,slate,sand,ink);
trim.fill(3,39,9,3,slate).fill(4,40,3,1,cyan).fill(8,40,2,1,fire);
for(let i=0;i<4;i++) trim.fill(25+i*4,39,3,2,steel).fill(25+i*4,39,3,1,sand);
trim.fill(43,39,3,2,teal).fill(43,39,2,1,cyan).frame(47,38,6,5,shadow,edge,slate);
const off=tile('glass',64,32,ink);
off.frame(0,0,48,32,ink,slate,night);
off.frame(1,1,46,30,'182732','354452','233643');
for(let y=3;y<18;y++) {
  off.fill(3,y,21-y,1,'293e4a');
  off.fill(26-y,y,2,1,'293e4a');
}
off.fill(5,4,8,1,'435664').fill(4,5,4,1,'354956');
const on=tile('boot',64,32,ink);
for(let y=1;y<31;y++) {
  const sky=['132535','162c3e','183345','183c4c','194958','225460','2a6a70','307678','388681','47968a'];
  on.fill(1,y,46,1,sky[Math.floor(y/3.1)]);
}
on.fill(4,4,8,1,mint).fill(4,6,4,1,teal);
on.fill(38,4,2,1,mint).fill(41,4,2,1,mint);
on.rune(12,9,[
  'xx   xx  xxxxxx    xxxxx',
  'xx   xx  xx   xx  xx    ',
  'xx   xx  xx   xx  xx    ',
  'xx   xx  xxxxxx   xx    ',
  ' xx xx   xx       xx    ',
  ' xx xx   xx       xx    ',
  '  xxx    xx        xxxxx'
], 'adffe1');
on.fill(12,18,15,1,mint).fill(28,18,4,1,fire).fill(33,18,3,1,gold);
for(let i=0;i<46;i++) {
  let h=4+Math.max(0,7-Math.abs(i-5),6-Math.abs(i-38),2-Math.abs(i-15));
  on.fill(i+1,31-h,1,h,teal).dot(i+1,31-h,mint);
  h=2+Math.max(0,6-Math.abs(i-1),4-Math.abs(i-11),3-Math.abs(i-32),7-Math.abs(i-44));
  on.fill(i+1,31-h,1,h,'122939');
}
on.fill(20,25,9,1,cyan).fill(22,27,5,1,mint).fill(23,29,2,1,teal);
on.dot(1,1,ink).dot(46,1,ink).dot(1,30,ink).dot(46,30,ink);
const vent=tile('vent',32,32,warm);
vent.frame(0,0,20,20,cream,shadow,warm);
for (let x=3;x<18;x+=2) {
  vent.fill(x,3,1,6,steel).fill(x,3,1,2,slate);
  vent.fill(x,14,1,3,shadow);
}
const tube=tile('tube_back',32,16,sand);
tube.frame(0,0,20,16,warm,shadow,sand);
for (let x=2;x<18;x+=2) tube.fill(x,2,1,5,slate);
tube.fill(2,10,8,4,cream).fill(3,11,5,1,steel).fill(3,12,3,1,shadow);
tube.fill(12,10,6,4,slate).fill(13,11,4,2,ink).dot(14,11,silver).dot(15,11,silver);

// Four rows of raised keys, with a different-sized stem for each modifier.
const keys=tile('keys',64,32,slate);
const keyColors = [
  [edge,shadow,cream], [cream,steel,sand], [gold,rust,fire], [cyan,teal,mint]
];
const rows=[
  [[4,2],4,4,4,4,4,4,4,[8,1]],
  [[6,1],4,4,4,4,4,4,4,[6,1]],
  [[7,1],4,4,4,4,4,4,[9,3]],
  [[5,1],[5,1],19,[5,1],[6,1]]
];
for(const [y,row] of rows.entries()) {
  let x=0;
  for (const entry of row) {
    const [w,c]=Array.isArray(entry) ? entry : [entry,0];
    keys.frame(x,y*5,w-1,4,...keyColors[c]);
    if (y<3 && !c) keys.dot(x+1,y*5+1,sand);
    x+=w;
  }
  if(x!==40) throw new Error('Invalid key row');
}
const mouse=tile('mouse',16,16,warm);
mouse.frame(0,0,8,14,edge,shadow,cream);
mouse.fill(1,5,6,1,slate).fill(3,0,1,5,slate).fill(3,1,2,3,teal).fill(3,1,1,2,cyan);
mouse.fill(3,10,2,1,sand);

for(const [id,tex] of Object.entries(tiles)) write(assets+'textures/block/'+id+'.png',tex.png());
const disk=new Tile(16,16);
disk.frame(1,1,14,14,slate,ink,teal).fill(2,2,12,11,mint).dot(14,1,null).dot(13,1,ink).dot(14,2,ink);
disk.fill(4,1,8,6,slate).fill(5,1,7,5,silver).fill(6,1,5,1,cream).fill(9,2,2,3,night);
disk.fill(3,8,10,6,night).fill(4,8,8,6,cream).fill(4,8,8,2,fire);
disk.fill(5,11,6,1,shadow).fill(5,12,3,1,shadow).dot(2,13,ink).dot(13,13,ink);
write(assets+'textures/item/floppy_disk.png',disk.png());
json(assets+'models/item/floppy_disk',{parent:'minecraft:item/generated',textures:{layer0:'voxelpc:item/floppy_disk'}});

// UVs below are texel rectangles. Minecraft uses coordinates on a 16-unit grid.
const dirs=['north','south','east','west','up','down'];
const uv=(texture,x,y,w,h,rotation=0)=>({texture,x,y,w,h,rotation});
const at=(texture,w,h,rotation=0)=>uv(texture,0,0,w,h,rotation);
function prism(from,to,base,overrides={},shade=true) {
  const faces={};
  for(const dir of dirs) {
    const value=Object.hasOwn(overrides,dir) ? overrides[dir] : base;
    if(value===null) continue;
    const {texture,x,y,w,h,rotation}=typeof value==='string' ? at(value,16,16) : value;
    const tile=tiles[texture];
    if(!tile || x+w>tile.w || y+h>tile.h) throw new Error('Bad UVs for '+texture);
    faces[dir]={
      uv:[16*x/tile.w,16*y/tile.h,16*(x+w)/tile.w,16*(y+h)/tile.h],
      texture:'#'+texture,
      ...(rotation ? {rotation} : {})
    };
  }
  return {from,to,faces,...(!shade ? {shade} : {})};
}
const blockPath=name=>'voxelpc:block/'+name;
function block(name,elements,gui,particle='case') {
  const textures={particle:blockPath(particle)};
  for (const {faces} of elements) for(const face of Object.values(faces)) {
    const key=face.texture.slice(1);
    textures[key]=blockPath(key);
  }
  json(assets+'models/block/'+name,{
    parent:'minecraft:block/block',textures,elements,
    ambientocclusion:false
  });
  const lit=name==='monitor';
  if(lit) json(assets+'models/block/monitor_lit',{
    parent:blockPath(name),textures:{glass:blockPath('boot')}
  });
  const [pitch,yaw,offset,scale]=gui;
  json(assets+'models/item/'+name,{
    parent:blockPath(lit ? 'monitor_lit' : name),
    display:{gui:{rotation:[pitch,yaw,0],translation:[0,offset,0],scale:[scale,scale,scale]}}
  });
  const variants={};
  for(const [dir,y] of Object.entries({north:0,east:90,south:180,west:270})) {
    for(const on of lit?[false,true]:[false]) {
      const variant='facing='+dir+(lit ? ',lit='+on:'');
      variants[variant]={model:blockPath(name+(on?'_lit':'')),y};
    }
  }
  json(assets+'blockstates/'+name,{variants});
}
const caseSide=at('tower_side',26,29);
block('tower',[
  prism([4.75,0,2.75],[6,0.5,13.75],'rubber',{up:null}),
  prism([10,0,2.75],[11.25,0.5,13.75],'rubber',{up:null}),
  prism([4,0.5,1.75],[12,15,15],'case',{
    north:null,south:at('tower_back',16,29),up:at('tower_top',8,13),down:'sand',east:caseSide,west:caseSide
  }),
  prism([4,0.5,1.25],[12,15,1.75],'warm',{
    north:at('tower_front',32,58),up:'case',down:'sand',south:null
  }),
  prism([4.75,10.5,1],[11.25,11.75,1.25],'slate',{north:at('drive',26,5),south:null}),
  prism([9.5,3,1],[11,4.5,1.25],'orange',{north:at('switch',6,6),south:null})
],[21,218,0.25,0.78]);
block('monitor',[
  prism([3,0,3],[13,0.25,13],'rubber',{up:null}),
  prism([3,0.25,3],[13,1,13],'sand',{north:'warm',up:'case'}),
  prism([6,1,6],[10,3.5,10],'slate',{up:null,down:null}),
  prism([1,3,2.25],[15,14,4],'case',{north:at('bezel',56,44),down:'sand',south:'warm'}),
  prism([2,5,2],[14,13,2.25],'rubber',{north:at('glass',48,32),south:null},false),
  prism([2,3.5,2],[3,4.25,2.25],'orange',{south:null}),
  prism([1.5,3.5,4],[14.5,13.5,9],'warm',{
    north:null,up:'case',east:at('vent',20,20),west:at('vent',20,20),down:'sand'
  }),
  prism([3,4,9],[13,12,14],'sand',{north:null,up:at('vent',20,20),south:at('tube_back',20,16)})
],[25,215,0.4,0.75]);
const keyboards=[
  prism([4,0,5],[15,0.25,11],'rubber',{up:null}),
  prism([4,0.25,5],[15,0.875,11],'warm',{up:'case',down:null}),
  prism([4.4,0.875,5.65],[14.6,0.94,10.6],'slate',{down:null})
];
for(let y=0;y<4;y++) {
  keyboards.push(prism([4.5,0.94,9.25-y*1.2],[14.5,1.5-y*0.125,10.45-y*1.2],'sand',{
    up:uv('keys',0,y*5,40,5,180),down:null,south:'slate'
  }));
}
keyboards.push(
  prism([1,0,5],[3.75,0.125,11],'slate'),
  prism([1.25,0.125,6],[3.5,0.375,9.5],'rubber',{down:null,up:null}),
  prism([1.25,0.375,6],[3.5,1,9.5],'warm',{up:at('mouse',8,14,180),down:null}),
  prism([2.125,1,8.5],[2.625,1.25,9.125],'slate',{down:null})
);
block('keyboard',keyboards,[53,205,4,0.98]);

const printable=id=>'voxelpc:'+id;
const definitions={
  tower:['ICI','IRI','IBI'],
  monitor:['III','GCG',' R '],
  keyboard:['BBB','IRI'],
  floppy_disk:null
};
const parts={I:'iron_ingot',C:'copper_ingot',R:'redstone',B:'stone_button',G:'glass_pane'};
const ingredient=name=>({item:'minecraft:'+name});
for(const [id,pattern] of Object.entries(definitions)) {
  const fullId=printable(id);
  const key={};
  if(pattern) for(const k of pattern.join('').replaceAll(' ','')) key[k]=ingredient(parts[k]);
  const recipe=pattern ? {type:'minecraft:crafting_shaped',pattern,key}
    : {type:'minecraft:crafting_shapeless',ingredients:['paper','iron_nugget','black_dye'].map(ingredient)};
  json(data+'recipes/'+id,{...recipe,category:'redstone',result:{item:fullId}});
  const unlock=pattern?'minecraft:redstone':'minecraft:paper';
  json(data+'advancements/recipes/redstone/'+id,{
    parent:'minecraft:recipes/root',
    criteria:{
      has_material:{trigger:'minecraft:inventory_changed',conditions:{items:[{items:[unlock]}]}},
      has_the_recipe:{trigger:'minecraft:recipe_unlocked',conditions:{recipe:fullId}}
    },
    requirements:[['has_material','has_the_recipe']],rewards:{recipes:[fullId]}
  });
  if(!pattern) continue;
  const entry={type:'minecraft:item',name:fullId};
  if(id==='tower') entry.functions=[{
    function:'minecraft:copy_nbt',source:'block_entity',
    ops:[{source:'MachineId',target:'BlockEntityTag.MachineId',op:'replace'}]
  }];
  json(data+'loot_tables/blocks/'+id,{
    type:'minecraft:block',
    pools:[{rolls:1,entries:[entry],conditions:[{condition:'minecraft:survives_explosion'}]}]
  });
}
json('data/minecraft/tags/blocks/mineable/pickaxe',{replace:false,values:['tower','monitor','keyboard'].map(printable)});
