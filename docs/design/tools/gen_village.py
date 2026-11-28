# Generates the village map v1 (Tiled JSON) + sprites.json + a private preview PNG.
import json, random, sys
from PIL import Image
import os
PACKS=os.environ.get('CTL_PACKS','/tmp/packs')  # unzipped packs, never in the repo
FARM=f'{PACKS}/farm/full version'; TOWN=f'{PACKS}/town/town full'
OUT=sys.argv[1]
random.seed(7)
W,H=64,48
# ---------- sprites (pack file + rect); refined by alpha bbox ----------
def bbox(path, box):
    im=Image.open(path).convert('RGBA').crop(box); b=im.getbbox(); return [box[0]+b[0], box[1]+b[1], b[2]-b[0], b[3]-b[1]]
FB=f'{FARM}/Buildings/buildings.png'; TB=f'{TOWN}/buildings/buildings_all.png'; FT=f'{FARM}/tiles/tiles.png'; TT=f'{TOWN}/tiles/tiles.png'
spr_src={
 'house/player':      ('farm','Buildings/buildings.png',FB,(0,36,66,114)),
 'building/barn':     ('farm','Buildings/buildings.png',FB,(0,108,72,194)),
 'building/coop':     ('farm','Buildings/buildings.png',FB,(0,200,64,276)),
 'house/timber':      ('farm','Buildings/buildings.png',FB,(0,445,76,532)),
 'house/thatched':    ('farm','Buildings/buildings.png',FB,(0,532,78,612)),
 'house/blue':        ('farm','Buildings/buildings.png',FB,(0,612,98,692)),
 'house/mossy':       ('farm','Buildings/buildings.png',FB,(0,698,96,772)),
 'building/village-hall': ('farm','Buildings/buildings.png',FB,(0,772,130,882)),
 'building/cooperative':  ('farm','Buildings/buildings.png',FB,(0,880,142,992)),
 'building/market':   ('farm','Buildings/buildings.png',FB,(0,994,96,1074)),
 'building/school':   ('town','buildings/buildings_all.png',TB,(0,180,194,292)),
 'building/library':  ('town','buildings/buildings_all.png',TB,(0,646,158,756)),
 'building/eatery':   ('town','buildings/buildings_all.png',TB,(0,290,94,384)),
 'prop/fountain':     ('town','tiles/tiles.png',TT,(0,256,40,290)),
 'prop/bridge':       ('town','tiles/tiles.png',TT,(0,547,82,596)),
 'prop/dock':         ('town','tiles/tiles.png',TT,(0,624,46,716)),
 'prop/playground':   ('town','tiles/tiles.png',TT,(0,446,78,504)),
 'prop/lamp':         ('town','tiles/tiles.png',TT,(288,256,304,290)),
 'tree/round':        ('farm','tiles/tiles.png',FT,(0,384,32,456)),
 'tree/pine':         ('farm','tiles/tiles.png',FT,(64,384,96,456)),
}
sprites={}
for k,(pack,rel,path,box) in spr_src.items():
    x,y,w,h=bbox(path,box); sprites[k]={'pack':pack,'file':rel,'x':x,'y':y,'w':w,'h':h}
# ---------- terrain on a vertex grid ----------
V=[['G']*(W+1) for _ in range(H+1)]
def rect(t,x0,y0,x1,y1):
    for y in range(y0,y1+1):
        for x in range(x0,x1+1): V[y][x]=t
rect('D',5,22,19,31)            # your farm field (tilled)
rect('S',22,13,40,25)           # plaza
rect('S',30,25,32,47)           # main road N-S (south)
rect('S',30,4,32,13)            # main road north
rect('S',2,33,46,35)            # main road W-E, stops at the bridge
rect('S',54,33,63,35)           # road continues east of the river
rect('S',21,15,23,33)           # farm lane
rect('S',2,15,23,17)            # lane past your house
rect('W',48,0,52,48)            # river (4 tiles)
rect('W',55,39,62,46)           # pond
# ---------- tile lookup from corner patterns ----------
P=json.load(open(os.environ.get('CTL_PATTERNS','patterns.json')))
COLS=864//16
def gid(c,r): return 1+r*COLS+c
look={'S':{},'D':{}}
for k in 'SD':
    for pat,lst in P[k]['patterns'].items():
        lst=[t for t in lst if not (k=='D' and t[1]==9 and t[0] in (8,9,10,11))]
        if lst: look[k][pat]=[gid(c,r) for c,r in lst]
    look[k][k*4]=[gid(c,(6 if k=='S' else 9)) for c in (5,6,7)]
look['W']={'WWWG':[gid(0,12)],'WWGG':[gid(1,12)],'WWGW':[gid(2,12)],'WGWG':[gid(0,13)],'GWGW':[gid(2,13)],'WGWW':[gid(0,14)],'GGWW':[gid(1,14)],'GWWW':[gid(2,14)],
 'GGGW':[gid(3,13)],'GGWG':[gid(4,13)],'GWGG':[gid(10,13)],'WGGG':[gid(11,13)],'WGGW':[gid(4,12)],'GWWG':[gid(3,12)],'WWWW':[gid(12,13)]}
GRASS=[gid(1,1),gid(1,4)]
ground=[]; water_gids=set(look['W']['WWWW'])
bad=0
for y in range(H):
    for x in range(W):
        cs=[V[y][x],V[y][x+1],V[y+1][x],V[y+1][x+1]]
        others={c for c in cs if c!='G'}
        if not others: ground.append(random.choice(GRASS)); continue
        if len(others)>1: bad+=1
        t=sorted(others)[0]; pat=''.join(c if c==t else 'G' for c in cs)
        ground.append(random.choice(look[t].get(pat,[GRASS[0]])))
assert bad==0, bad
# ---------- objects ----------
objs=[]; coll=[]; oid=[1]
def nid(): oid[0]+=1; return oid[0]
def place(name,tx,ty,label=None,collide=True):
    s=sprites[name]; x=round(tx*16); y=round(ty*16)  # bottom-left anchor at tile (tx,ty)
    o={'id':nid(),'name':label or name,'type':'sprite','x':x,'y':y-s['h'],'width':s['w'],'height':s['h'],'properties':[{'name':'sprite','type':'string','value':name}]}
    objs.append(o)
    if collide:
        fh=min(s['h']//2,32) if not name.startswith('tree') else 8
        fx=x+(0 if not name.startswith('tree') else s['w']//2-6); fw=s['w'] if not name.startswith('tree') else 12
        coll.append({'id':nid(),'name':label or name,'x':fx,'y':y-fh,'width':fw,'height':fh})
# plaza and town
place('building/market',27,14,'Market')
place('prop/fountain',30,20,'Fountain')
place('building/village-hall',34,13,'Village Hall')
place('building/cooperative',35,32,'Cooperative')
place('building/eatery',22,32,'Eatery (Mel)')
place('building/library',13,46,'Library (Iris)')
place('building/school',34,47,'School')
place('prop/playground',22,46,'Playground',False)
for tx,ty in [(23,26),(39,26),(29,36),(33,36)]: place('prop/lamp',tx,ty,'Lamp')
# your farm
place('house/player',3,20,'Your house')
place('building/coop',14,21,'Coop')
place('building/barn',19,20,'Pen and barn')
# east of the river
place('prop/bridge',47,36.2,'Bridge',False)
place('house/timber',55,14,'Raf\'s house'); place('house/thatched',57,26,'Nita\'s house'); place('house/blue',54,32,'Marco\'s house')
place('house/mossy',2,46,'Ben\'s house')
place('prop/dock',57,44,'Fishing dock',False)
# trees: north edge, west edge, scattered
for tx in range(0,46,3):
    place(random.choice(['tree/pine','tree/pine','tree/round']),tx,3+(tx//3)%2)
for tx in range(55,64,3): place('tree/pine',tx,4+(tx//3)%2)
for (tx,ty) in [(0,10),(0,14),(42,10),(44,20),(25,30),(40,30),(45,44),(60,22),(62,30),(20,40),(8,40)]: place('tree/round',tx,ty)
# spawn points and places
spawns=[{'id':nid(),'name':'player-start','x':5*16,'y':21*16,'width':0,'height':0,'point':True},
        {'id':nid(),'name':'market-door','x':31*16,'y':14*16,'width':0,'height':0,'point':True}]
places=[]
for n,(x0,y0,x1,y1) in {'Your farm':(2,15,22,32),'Plaza':(22,13,41,26),'Market':(27,9,33,14),'Village Hall':(34,7,42,13),'Cooperative':(35,27,44,32),
  'Eatery':(22,27,28,32),'School':(34,40,46,47),'Library':(13,40,23,46),'River':(48,0,52,48),'Fishing dock':(55,38,63,47),'Forest':(0,0,46,4)}.items():
    places.append({'id':nid(),'name':n,'x':x0*16,'y':y0*16,'width':(x1-x0)*16,'height':(y1-y0)*16})
tileset={'firstgid':1,'name':'farm-terrain','image':'packs/farm/tiles/tiles.png','imagewidth':864,'imageheight':800,'tilewidth':16,'tileheight':16,'columns':COLS,'tilecount':COLS*50,'margin':0,'spacing':0,
 'tiles':[{'id':g-1,'properties':[{'name':'blocked','type':'bool','value':True}]} for g in sorted(water_gids)]}
tmj={'type':'map','version':'1.10','tiledversion':'1.10.2','orientation':'orthogonal','renderorder':'right-down','width':W,'height':H,'tilewidth':16,'tileheight':16,'infinite':False,
 'properties':[{'name':'name','type':'string','value':'Village v1'},{'name':'atlas','type':'string','value':'Assets/Atlas/v1'}],
 'nextlayerid':6,'nextobjectid':oid[0]+1,'tilesets':[tileset],
 'layers':[{'id':1,'name':'ground','type':'tilelayer','width':W,'height':H,'x':0,'y':0,'opacity':1,'visible':True,'data':ground},
           {'id':2,'name':'objects','type':'objectgroup','draworder':'topdown','objects':objs,'opacity':1,'visible':True,'x':0,'y':0},
           {'id':3,'name':'collision','type':'objectgroup','objects':coll,'opacity':1,'visible':False,'x':0,'y':0},
           {'id':4,'name':'spawns','type':'objectgroup','objects':spawns,'opacity':1,'visible':True,'x':0,'y':0},
           {'id':5,'name':'places','type':'objectgroup','objects':places,'opacity':1,'visible':False,'x':0,'y':0}]}
json.dump(tmj,open(f'{OUT}/village-v1.tmj','w'),indent=1)
json.dump({'version':1,'grid':16,'sources':{'farm':'Packs (raw)/farm.zip → full version/','town':'Packs (raw)/town full.zip → town full/'},'sprites':sprites},open(f'{OUT}/sprites.json','w'),indent=1)
# ---------- preview (private: contains pack art) ----------
T=Image.open(FT).convert('RGBA'); img=Image.new('RGBA',(W*16,H*16),(0,0,0,255))
for i,g in enumerate(ground):
    c,r=(g-1)%COLS,(g-1)//COLS; img.alpha_composite(T.crop((c*16,r*16,c*16+16,r*16+16)),((i%W)*16,(i//W)*16))
cache={}
for o in sorted(objs,key=lambda o:o['y']+o['height']):
    s=sprites[o['properties'][0]['value']]; p=FB if s['file'].startswith('Buildings') else (TB if s['file'].startswith('buildings') else (FT if s['pack']=='farm' else TT))
    if p not in cache: cache[p]=Image.open(p).convert('RGBA')
    img.alpha_composite(cache[p].crop((s['x'],s['y'],s['x']+s['w'],s['y']+s['h'])),(o['x'],o['y']))
img.save(os.environ.get('CTL_PREVIEW','/tmp/village-v1-preview.png'))  # private: contains pack art, never commit
print('ok', len(objs), 'objects', len(coll), 'colliders')
