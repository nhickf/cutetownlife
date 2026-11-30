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
 'house/player':      ('farm','Buildings/buildings.png',FB,(0,36,63,112)),   # stops above the doorstep patch and the next sprite's post
 'house/player-2':    ('farm','Buildings/buildings.png',FB,(580,36,652,112)),   # after house upgrade 1 (D-804)
 'house/player-3':    ('farm','Buildings/buildings.png',FB,(976,36,1071,114)),  # after house upgrade 2 (D-804)
 'building/barn':     ('farm','Buildings/buildings.png',FB,(0,114,72,194)),
 'building/coop':     ('farm','Buildings/buildings.png',FB,(0,200,64,276)),
 'house/timber':      ('farm','Buildings/buildings.png',FB,(0,452,76,532)),
 'house/thatched':    ('farm','Buildings/buildings.png',FB,(0,532,78,612)),
 'house/blue':        ('farm','Buildings/buildings.png',FB,(0,612,98,692)),
 'house/mossy':       ('farm','Buildings/buildings.png',FB,(0,698,96,772)),
 'building/village-hall': ('farm','Buildings/buildings.png',FB,(0,772,130,882)),
 'building/cooperative':  ('farm','Buildings/buildings.png',FB,(0,880,142,992)),
 'building/market':   ('farm','Buildings/buildings.png',FB,(0,994,96,1074)),
 'building/school':   ('town','buildings/buildings_all.png',TB,(0,180,194,292)),
 'building/library':  ('town','buildings/buildings_all.png',TB,(0,646,158,756)),
 'building/eatery':   ('town','buildings/buildings_all.png',TB,(0,290,94,384)),
 'building/hardware-store': ('town','buildings/buildings_all.png',TB,(0,756,96,852)),
 'prop/fountain':     ('town','tiles/tiles.png',TT,(0,256,40,290)),
 'prop/bridge':       ('town','tiles/tiles.png',TT,(0,547,82,596)),
 'prop/dock':         ('town','tiles/tiles.png',TT,(0,624,46,716)),
 'prop/playground':   ('town','tiles/tiles.png',TT,(0,452,78,504)),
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
# Grid plan (vertex coords). Roads are 3 tiles wide and straight; every building sits on a lot facing a road.
rect('S',18,10,46,22)           # plaza (28 x 12), centred on x = 32
rect('S',30,22,34,48)           # main street south from the plaza (4 wide, centre 32)
rect('S',0,30,46,33)            # main road west-east (3 wide), ends at the river bank
rect('S',54,30,64,33)           # main road east of the bridge
rect('S',2,16,18,19)            # farm lane to the plaza
rect('S',0,44,30,47)            # south street
rect('S',34,44,46,47)           # south street, east of the main street (Hardware Store)
rect('D',3,21,16,28)            # your field (13 x 7)
rect('W',48,0,52,48)            # river (4 wide)
rect('W',55,37,63,46)           # fishing pond
PATHS=[]                        # door paths are added when buildings are placed
# ---------- objects ----------
objs=[]; coll=[]; oid=[1]
def nid(): oid[0]+=1; return oid[0]
def put(name,x,y_bottom,label=None,collide=True):
    s=sprites[name]; x=int(round(x)); y=int(y_bottom)
    objs.append({'id':nid(),'name':label or name,'type':'sprite','x':x,'y':y-s['h'],'width':s['w'],'height':s['h'],'properties':[{'name':'sprite','type':'string','value':name}]})
    if collide:
        tree=name.startswith('tree')
        fh=8 if tree else min(s['h']//2,48); fw=12 if tree else s['w']; fx=x+(s['w']//2-6 if tree else 0)
        coll.append({'id':nid(),'name':label or name,'x':fx,'y':y-fh,'width':fw,'height':fh})
def lot(name,tx0,tx1,ty_bottom,label,path_to=None):
    """Centre a building on a lot of whole tiles; its bottom edge sits on tile row ty_bottom. A 2-tile path runs
    from the door (centre of the front) down to row path_to."""
    s=sprites[name]; cx=(tx0+tx1)*8
    put(name,cx-s['w']/2,ty_bottom*16,label)
    if path_to is not None:
        c=(tx0+tx1)//2; rect('S',c-1,ty_bottom,c+1,path_to)
# north of the plaza: Village Hall, Market, Cooperative (symmetric about x = 32)
lot('building/village-hall',19,28,10,'Village Hall')
lot('building/market',29,35,10,'Market')
lot('building/cooperative',36,45,10,'Cooperative')
put('prop/fountain',32*16-sprites['prop/fountain']['w']/2,16*16+sprites['prop/fountain']['h']//2,'Fountain')
for tx,ty in [(19,22),(45,22),(19,11),(45,11)]: put('prop/lamp',tx*16-8,ty*16,'Lamp',False)
# between the plaza and the main road, facing the road
lot('building/eatery',22,28,29,'Eatery (Mel)',30)
lot('building/library',36,46,29,'Library (Iris)',30)
# your farm on the lane
lot('house/player',3,8,15,'Your house',16)
# the house grows in place (D-804): same lot, same centre; the engine swaps the sprite and rebuilds its collider
objs[-1]['properties']+= [{'name':'upgraded_sprite','type':'string','value':'house/player-2'},
                          {'name':'upgraded_sprite_2','type':'string','value':'house/player-3'}]
lot('building/coop',9,13,15,'Coop',16)
lot('building/barn',13,18,15,'Pen and barn',16)
# south of the main road, facing the south street
lot('building/school',16,29,43,'School',44)
lot('house/thatched',2,7,43,'Nita\'s house',44)
lot('house/mossy',8,14,43,'Ben\'s house',44)
put('prop/playground',35*16,43*16,'Playground',False)
lot('building/hardware-store',40,46,43,'Hardware Store',44)
# east of the river, facing the east road
put('prop/bridge',48*16-(sprites['prop/bridge']['w']-64)/2,30*16+sprites['prop/bridge']['h'],'Bridge',False)
lot('house/timber',53,57,29,'Raf\'s house',30)
lot('house/blue',56,62,18,'Marco\'s house',30)
put('prop/dock',59*16-sprites['prop/dock']['w']/2,46*16,'Fishing dock',False)
# trees: two straight rows along the north edge, evenly spaced; pairs flank the main street
for tx in range(0,47,2): put('tree/pine' if (tx//2)%3 else 'tree/round',tx*16,3*16)
for tx in range(1,47,2): put('tree/pine',tx*16,1*16+8)
for tx in range(53,64,2): put('tree/pine',tx*16,3*16)
for ty in (26,38): put('tree/round',28*16,ty*16); put('tree/round',35*16,ty*16)
# your plots (CTL-602): 3 rows of 10 in the field, a walking row above and below each; plot N is the engine's
# player.plots[N] (30 = the city cap), the first 4 (a new farmer's) nearest the house
for n,(tx,ty) in enumerate((tx,ty) for ty in (22,24,26) for tx in range(4,14)):
    objs.append({'id':nid(),'name':f'Plot {n+1}','type':'plot','x':tx*16,'y':ty*16,'width':16,'height':16,
                 'properties':[{'name':'use','type':'string','value':'plot'},{'name':'plot','type':'int','value':n}]})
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
# spawn points and places
spawns=[{'id':nid(),'name':'player-start','x':int(5.5*16),'y':16*16+8,'width':0,'height':0,'point':True},
        {'id':nid(),'name':'market-door','x':32*16,'y':10*16+8,'width':0,'height':0,'point':True}]
places=[]
# Named areas in tiles (x, y, w, h); they follow the lots above. Used by the Map app and NPC routines.
for n,(x0,y0,w,h) in {'Your farm':(2,9,16,20),'Your house':(3,10,5,6),'Plaza':(18,10,28,12),'Market':(29,5,6,6),
  'Village Hall':(19,3,9,8),'Cooperative':(36,3,9,8),'Eatery':(22,23,6,7),'Library':(36,22,10,8),
  'School':(16,36,13,8),'Playground':(35,39,5,5),'Nita\'s house':(2,38,5,6),'Ben\'s house':(8,39,6,5),
  'River':(48,0,4,48),'Bridge':(47,30,6,3),'Raf\'s house':(53,24,5,6),'Marco\'s house':(56,13,6,6),
  'Fishing dock':(55,37,8,9),'Forest':(0,0,47,3),'Hardware Store':(40,36,7,8)}.items():
    places.append({'id':nid(),'name':n,'x':x0*16,'y':y0*16,'width':w*16,'height':h*16})
# doors: a door rect on the village side leads into an interior map (gen_interior.py); interiors lead back to a spawn
spawns.append({'id':nid(),'name':'house-door','x':88,'y':248,'width':0,'height':0,'point':True})
door_props=lambda m,sp,up=None: [{'name':'target_map','type':'string','value':m},{'name':'target_spawn','type':'string','value':sp}]+([{'name':'upgraded_map','type':'string','value':up}] if up else [])
HOUSE_UP=[{'name':'upgraded_map_2','type':'string','value':'house-3'},{'name':'upgraded_door_x_2','type':'int','value':68}]  # house-3's door sits left of centre
spawns.append({'id':nid(),'name':'hardware-door','x':688,'y':43*16+8,'width':0,'height':0,'point':True})
spawns.append({'id':nid(),'name':'coop-door','x':669,'y':10*16+8,'width':0,'height':0,'point':True})
doors=[{'id':nid(),'name':'Your house','type':'door','x':80,'y':224,'width':16,'height':16,'properties':door_props('house-1','door','house-2')+HOUSE_UP},
       {'id':nid(),'name':'Hardware Store','type':'door','x':680,'y':43*16-16,'width':16,'height':16,'properties':door_props('hardware-store','door')},
       {'id':nid(),'name':'Market','type':'door','x':505,'y':10*16-16,'width':16,'height':16,'properties':door_props('market','door')},
       {'id':nid(),'name':'Cooperative','type':'door','x':661,'y':10*16-16,'width':16,'height':16,'properties':door_props('cooperative','door')}]
# your market stall (CTL-604) on the plaza, left of the market's path; no stall art yet: the atlas draws its placeholder
objs.append({'id':nid(),'name':'Your stall','type':'sprite','x':26*16,'y':12*16,'width':32,'height':16,
             'properties':[{'name':'sprite','type':'string','value':'prop/stall'},{'name':'use','type':'string','value':'stall'}]})
coll.append({'id':nid(),'name':'Your stall','x':26*16,'y':12*16,'width':32,'height':16})
# Mel's eatery (CTL-606): its door at the front centre of the lot (tiles 22..28, bottom row 29), as the store's
spawns.append({'id':nid(),'name':'eatery-door','x':400,'y':29*16+8,'width':0,'height':0,'point':True})
doors.append({'id':nid(),'name':'Eatery','type':'door','x':392,'y':29*16-16,'width':16,'height':16,'properties':door_props('eatery','door')})
# fishing (CTL-705): the crab traps on the river's west bank (before the river: a tie in reach goes to them), then the
# pond's and the river's whole-water tiles as fishing spots (`spot` = the engine's FishingSpot)
use=lambda u,extra=[]: [{'name':'use','type':'string','value':u}]+extra
spot=lambda s: [{'name':'spot','type':'string','value':s}]
objs.append({'id':nid(),'name':'Crab traps','type':'traps','x':47*16,'y':38*16,'width':16,'height':16,'properties':use('traps')})
objs.append({'id':nid(),'name':'Pond','type':'fish','x':55*16,'y':37*16,'width':8*16,'height':9*16,'properties':use('fish',spot('POND'))})
objs.append({'id':nid(),'name':'River','type':'fish','x':48*16,'y':0,'width':4*16,'height':48*16,'properties':use('fish',spot('RIVER'))})
tileset={'firstgid':1,'name':'farm-terrain','image':'packs/farm/tiles/tiles.png','imagewidth':864,'imageheight':800,'tilewidth':16,'tileheight':16,'columns':COLS,'tilecount':COLS*50,'margin':0,'spacing':0,
 'tiles':[{'id':g-1,'properties':[{'name':'blocked','type':'bool','value':True}]} for g in sorted(water_gids)]}
tmj={'type':'map','version':'1.10','tiledversion':'1.10.2','orientation':'orthogonal','renderorder':'right-down','width':W,'height':H,'tilewidth':16,'tileheight':16,'infinite':False,
 'properties':[{'name':'name','type':'string','value':'Village v1'},{'name':'atlas','type':'string','value':'Assets/Atlas/v1'}],
 'nextlayerid':7,'nextobjectid':oid[0]+1,'tilesets':[tileset],
 'layers':[{'id':1,'name':'ground','type':'tilelayer','width':W,'height':H,'x':0,'y':0,'opacity':1,'visible':True,'data':ground},
           {'id':2,'name':'objects','type':'objectgroup','draworder':'topdown','objects':objs,'opacity':1,'visible':True,'x':0,'y':0},
           {'id':3,'name':'collision','type':'objectgroup','objects':coll,'opacity':1,'visible':False,'x':0,'y':0},
           {'id':4,'name':'spawns','type':'objectgroup','objects':spawns,'opacity':1,'visible':True,'x':0,'y':0},
           {'id':5,'name':'places','type':'objectgroup','objects':places,'opacity':1,'visible':False,'x':0,'y':0},
           {'id':6,'name':'doors','type':'objectgroup','objects':doors,'opacity':1,'visible':False,'x':0,'y':0}]}
json.dump(tmj,open(f'{OUT}/village-v1.tmj','w'),indent=1)
json.dump({'version':1,'grid':16,'sources':{'farm':'Packs (raw)/farm.zip → full version/','town':'Packs (raw)/town full.zip → town full/'},'sprites':sprites},open(f'{OUT}/sprites.json','w'),indent=1)
# ---------- preview (private: contains pack art) ----------
T=Image.open(FT).convert('RGBA'); img=Image.new('RGBA',(W*16,H*16),(0,0,0,255))
for i,g in enumerate(ground):
    c,r=(g-1)%COLS,(g-1)//COLS; img.alpha_composite(T.crop((c*16,r*16,c*16+16,r*16+16)),((i%W)*16,(i//W)*16))
cache={}
for o in sorted((o for o in objs if o['type']=='sprite'),key=lambda o:o['y']+o['height']):
    s=sprites[o['properties'][0]['value']]; p=FB if s['file'].startswith('Buildings') else (TB if s['file'].startswith('buildings') else (FT if s['pack']=='farm' else TT))
    if p not in cache: cache[p]=Image.open(p).convert('RGBA')
    img.alpha_composite(cache[p].crop((s['x'],s['y'],s['x']+s['w'],s['y']+s['h'])),(o['x'],o['y']))
img.save(os.environ.get('CTL_PREVIEW','/tmp/village-v1-preview.png'))  # private: contains pack art, never commit
print('ok', len(objs), 'objects', len(coll), 'colliders')
