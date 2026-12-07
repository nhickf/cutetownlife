# Generates interior maps (Tiled JSON) + interior sprite rects + private preview PNGs.
# Rooms are built from the Cozy Town interior sheet (packs/town/interior/interior.png), on the 16 px grid:
#   wall-top border (4 corners + 4 edges), a 2-tile wall face along the top, a floor, furniture as sprite objects.
# Usage: python3 gen_interior.py docs/design   (writes maps/<room>.tmj and atlas/interior-v1.json)
#   env CTL_PACKS = unzipped packs (never in the repo); CTL_PREVIEW = a private folder for preview PNGs (pack art: never in git)
import json, os, sys
from PIL import Image

PACKS = os.environ.get('CTL_PACKS', '/tmp/packs')
SHEET_REL = 'packs/town/interior/interior.png'
SHEET = f'{PACKS}/town/town full/interior/interior.png'
OUT = sys.argv[1]
COLS = 139  # sheet is 2224 x 1040 = 139 x 65 tiles

def gid(tx, ty): return 1 + ty * COLS + tx

# ---------- tile kit (sheet tile coords) ----------
BORDERS = {  # wall-top outline, per colour family: corners and edges
    'wood': {'tl': (0, 0), 'tr': (1, 0), 'bl': (0, 1), 'br': (1, 1), 'l': (0, 3), 'r': (1, 3), 't': (0, 4), 'b': (2, 4)},
}
WALLS = {  # 2-tile wall faces: plain and with a window (2 wide), top row then bottom row
    'green': {'plain': (0, 31), 'window': (1, 31)},
    'teal': {'plain': (5, 31), 'window': (6, 31)},
}
FLOORS = {  # repeating patterns: (tile x, tile y, size n for an n x n block)
    'wood': (6, 27, 2), 'parquet': (0, 33, 1), 'planks': (5, 33, 1),
}

# ---------- furniture: sheet rect searched by alpha bbox ----------
sheet = Image.open(SHEET).convert('RGBA')
def bbox(tx0, ty0, tx1, ty1):
    box = (tx0 * 16, ty0 * 16, tx1 * 16, ty1 * 16); b = sheet.crop(box).getbbox()
    return {'pack': 'town', 'file': 'interior/interior.png', 'x': box[0] + b[0], 'y': box[1] + b[1], 'w': b[2] - b[0], 'h': b[3] - b[1]}
SPRITES = {
    'interior/bed-metal': bbox(49, 40, 51, 42),
    'interior/chest-wood': bbox(20, 30, 22, 32),
    'interior/wardrobe': bbox(23, 30, 25, 33),
    'interior/table-wood': bbox(54, 31, 56, 32),
    'interior/chair-wood': bbox(57, 31, 58, 32),
    'interior/rug-oval': bbox(32, 26, 35, 28),
    'interior/plant': bbox(5, 44, 6, 46),
    'interior/kitchen-counter': bbox(57, 40, 61, 41),
    'interior/kitchen-stove': bbox(61, 39, 62, 41),
    'interior/kitchen-sink': bbox(62, 40, 63, 41),
    'interior/cabinet-wall': bbox(57, 39, 59, 40),
    'interior/counter-shop': bbox(105, 27, 108, 29),
    'interior/barrel': bbox(118, 33, 119, 34),
    'interior/deco-hammer': bbox(37, 39, 38, 40),
    'interior/deco-tongs': bbox(35, 39, 36, 40),
    'interior/deco-gloves': bbox(38, 39, 39, 40),
    'interior/plant-small': bbox(115, 27, 116, 28),
    'interior/counter-u': bbox(110, 30, 114, 33),
    'interior/shelf-veggie': bbox(12, 52, 15, 54),
    'interior/shelf-fruit': bbox(15, 50, 18, 52),
}

# ---------- room builder ----------
class Room:
    def __init__(self, name, w, h, wall='green', border='wood', floor='wood', door_x=None):
        self.name, self.w, self.h = name, w, h
        self.floor = [[0] * w for _ in range(h)]; self.walls = [[0] * w for _ in range(h)]
        self.objs, self.coll, self.spawns, self.doors = [], [], [], []
        self.oid = 1; self.door_x = door_x if door_x is not None else w // 2
        fx, fy, fn = FLOORS[floor]
        for y in range(h):
            for x in range(w): self.floor[y][x] = gid(fx + x % fn, fy + y % fn)
        wl = WALLS[wall]
        for x in range(w):
            self.floor[0][x] = gid(wl['plain'][0], wl['plain'][1]); self.floor[1][x] = gid(wl['plain'][0], wl['plain'][1] + 1)
        b = BORDERS[border]
        for x in range(1, w - 1): self.walls[0][x] = gid(*b['t'])
        for x in range(1, w - 1):
            if x != self.door_x: self.walls[h - 1][x] = gid(*b['b'])
        for y in range(1, h - 1): self.walls[y][0] = gid(*b['l']); self.walls[y][w - 1] = gid(*b['r'])
        self.walls[0][0] = gid(*b['tl']); self.walls[0][w - 1] = gid(*b['tr'])
        self.walls[h - 1][0] = gid(*b['bl']); self.walls[h - 1][w - 1] = gid(*b['br'])
        self.wl = wl
        # collision: wall face rows, side columns, bottom row except the door
        self.block(0, 0, w, 2); self.block(0, 0, 1, h); self.block(w - 1, 0, 1, h)
        self.block(0, h - 1, self.door_x, 1); self.block(self.door_x + 1, h - 1, w - self.door_x - 1, 1)
        self.spawn('door', self.door_x * 16 + 8, (h - 2) * 16 + 8)
        self.doors.append(self.obj('door', 'door', self.door_x * 16, (h - 1) * 16, 16, 16))

    def nid(self): self.oid += 1; return self.oid
    def obj(self, name, typ, x, y, w, h, props=None):
        o = {'id': self.nid(), 'name': name, 'type': typ, 'x': x, 'y': y, 'width': w, 'height': h, 'rotation': 0, 'visible': True}
        if props: o['properties'] = props
        return o
    def block(self, tx, ty, tw, th): self.coll.append(self.obj('', 'blocked', tx * 16, ty * 16, tw * 16, th * 16))
    def spawn(self, name, x, y): self.spawns.append({'id': self.nid(), 'name': name, 'x': x, 'y': y, 'width': 0, 'height': 0, 'point': True})
    def window(self, tx):
        for dx in range(2):
            self.floor[0][tx + dx] = gid(self.wl['window'][0] + dx, self.wl['window'][1])
            self.floor[1][tx + dx] = gid(self.wl['window'][0] + dx, self.wl['window'][1] + 1)
    def partition(self, tx, gap):
        """An inner wall down tile column tx (below the wall face), open on the rows in gap (the doorway)."""
        b = BORDERS['wood']
        for y in range(2, self.h - 1):
            if y in gap: continue
            self.walls[y][tx] = gid(*b['l']); self.block(tx, y, 1, 1)
        # nothing on rows 0-1: the inner wall stops at the foot of the wall face instead of crossing it
    def put(self, sprite, tx, ty_bottom, dx=0, dy=0, collide=True, use=None, label=None, depth=0):
        """Place a sprite with its bottom edge on the bottom of tile row ty_bottom (+dy px), left edge at tile tx (+dx px)."""
        s = SPRITES[sprite]; x = tx * 16 + dx; y = (ty_bottom + 1) * 16 - s['h'] + dy
        props = [{'name': 'sprite', 'type': 'string', 'value': sprite}]
        if use: props.append({'name': 'use', 'type': 'string', 'value': use})
        if depth: props.append({'name': 'depth', 'type': 'int', 'value': depth})  # added to the bottom edge when depth-sorting (things on a counter)
        self.objs.append(self.obj(label or sprite.split('/')[1], 'sprite', x, y, s['w'], s['h'], props))
        if collide:  # the bottom 16 px (or the whole sprite if shorter) blocks
            ch = min(16, s['h']); self.coll.append(self.obj('', 'blocked', x, y + s['h'] - ch, s['w'], ch))

    def tmj(self, props):
        layer = lambda i, n, d: {'id': i, 'name': n, 'type': 'tilelayer', 'width': self.w, 'height': self.h, 'data': [v for r in d for v in r], 'opacity': 1, 'visible': True, 'x': 0, 'y': 0}
        group = lambda i, n, o: {'id': i, 'name': n, 'type': 'objectgroup', 'objects': o, 'opacity': 1, 'visible': True, 'x': 0, 'y': 0}
        return {'type': 'map', 'version': '1.10', 'tiledversion': '1.10.2', 'orientation': 'orthogonal', 'renderorder': 'right-down',
                'width': self.w, 'height': self.h, 'tilewidth': 16, 'tileheight': 16, 'infinite': False,
                'properties': [{'name': k, 'type': 'string', 'value': v} for k, v in props.items()],
                'nextlayerid': 7, 'nextobjectid': self.oid + 1,
                'tilesets': [{'firstgid': 1, 'name': 'town-interior', 'image': SHEET_REL, 'imagewidth': 2224, 'imageheight': 1040,
                              'tilewidth': 16, 'tileheight': 16, 'columns': COLS, 'tilecount': COLS * 65, 'margin': 0, 'spacing': 0}],
                'layers': [layer(1, 'ground', self.floor), layer(2, 'walls', self.walls), group(3, 'objects', self.objs),
                           group(4, 'collision', self.coll), group(5, 'spawns', self.spawns), group(6, 'doors', self.doors)]}

    def preview(self, scale=4):
        pad = 16; im = Image.new('RGBA', (self.w * 16 + pad * 2, self.h * 16 + pad * 2), (24, 20, 28, 255))
        def tile(g, x, y):
            if not g: return
            t = g - 1; tx, ty = t % COLS, t // COLS
            im.alpha_composite(sheet.crop((tx * 16, ty * 16, tx * 16 + 16, ty * 16 + 16)), (pad + x * 16, pad + y * 16))
        for y in range(self.h):
            for x in range(self.w): tile(self.floor[y][x], x, y)
        dep = lambda o: next((p['value'] for p in o['properties'] if p['name'] == 'depth'), 0)
        for o in sorted(self.objs, key=lambda o: o['y'] + o['height'] + dep(o)):
            s = SPRITES[o['properties'][0]['value']]
            im.alpha_composite(sheet.crop((s['x'], s['y'], s['x'] + s['w'], s['y'] + s['h'])), (pad + o['x'], pad + o['y']))
        for y in range(self.h):
            for x in range(self.w): tile(self.walls[y][x], x, y)
        return im.resize((im.width * scale, im.height * scale), Image.NEAREST)

def write(room, props):
    os.makedirs(f'{OUT}/maps', exist_ok=True)
    json.dump(room.tmj(props), open(f'{OUT}/maps/{room.name}.tmj', 'w'), indent=1)
    if os.environ.get('CTL_PREVIEW'): room.preview().save(f"{os.environ['CTL_PREVIEW']}/{room.name}-preview.png")

def link(room, target_map, target_spawn):
    room.doors[0]['properties'] = [{'name': 'target_map', 'type': 'string', 'value': target_map},
                                   {'name': 'target_spawn', 'type': 'string', 'value': target_spawn}]

# Your house comes with only what day one needs: the bed (sleep) and one storage chest. Everything else is
# furniture the player buys and places in Decorate mode (D-805); upgrades only add floor space and rooms (D-804).
# The bed and chest carry the property movable=true: they start here and can be moved like any furniture.
# CTL-854: each starts on whole tiles inside the floor (footprint: the bed 2 x 2, the chest 2 x 1, left edge at the
# tile), as core:sim's HouseRooms says; HouseRoomsTest holds the maps to it.
def starter(r, bed, chest, wake):
    r.put('interior/bed-metal', *bed, use='sleep', label='bed')
    r.objs[-1]['properties'].append({'name': 'movable', 'type': 'bool', 'value': True})
    r.spawn('wake', *wake)   # where the player stands each morning, beside the bed (D-604); follows the bed when moved
    r.put('interior/chest-wood', chest[0], chest[1], dx=chest[2], use='storage', label='storage chest')
    r.objs[-1]['properties'].append({'name': 'movable', 'type': 'bool', 'value': True})

def house_1():  # the starting house: one room, 8 x 7 tiles (inside 6 x 4)
    r = Room('house-1', 8, 7, wall='green', floor='wood', door_x=3)
    r.window(4)
    starter(r, (5, 3), (2, 2, 1), (4 * 16 + 8, 3 * 16 + 8))  # CTL-854: the bed off the east wall
    link(r, 'village-v1', 'house-door'); return r

def house_2():  # house upgrade 1: the same room, bigger (11 x 8)
    r = Room('house-2', 11, 8, wall='green', floor='wood', door_x=5)
    r.window(4); r.window(7)
    starter(r, (8, 3), (5, 2, 1), (7 * 16 + 8, 3 * 16 + 8))  # CTL-854: the bed off the east wall
    link(r, 'village-v1', 'house-door'); return r

def house_3():  # house upgrade 2: one room again, bigger still (14 x 9)
    r = Room('house-3', 14, 9, wall='green', floor='wood', door_x=4)
    r.window(2); r.window(5); r.window(10)
    starter(r, (11, 3), (5, 2, 0), (10 * 16 + 8, 3 * 16 + 8))
    link(r, 'village-v1', 'house-door'); return r

def hardware_store():  # D-401's store: a counter with the clerk behind it, shelves, barrels of nails and tools
    r = Room('hardware-store', 10, 8, wall='teal', floor='parquet', door_x=4)
    r.window(1); r.window(7)
    r.put('interior/cabinet-wall', 1, 2, dx=4, label='shelf'); r.put('interior/cabinet-wall', 7, 2, dx=3, label='shelf')
    r.put('interior/counter-shop', 3, 4, dx=8, use='shop', label='counter')
    r.objs[-1]['properties'].append({'name': 'shop', 'type': 'string', 'value': 'HARDWARE_STORE'})
    r.put('interior/deco-gloves', 3, 3, dx=10, dy=4, collide=False, label='gloves', depth=40)
    r.put('interior/deco-hammer', 4, 3, dx=10, dy=4, collide=False, label='hammer', depth=40)
    r.put('interior/deco-tongs', 5, 3, dx=4, dy=4, collide=False, label='tongs', depth=40)
    r.put('interior/barrel', 1, 6, dx=2, label='barrel of nails'); r.put('interior/barrel', 2, 6, dx=2, label='barrel of nails')
    r.put('interior/plant-small', 8, 6, dx=0, label='plant')
    r.spawn('clerk', 5 * 16, 2 * 16 + 12)   # behind the counter, where the shopkeeper stands
    link(r, 'village-v1', 'hardware-door'); return r

def counter(r, sprite, tx, ty, shop, label, dx=0, clerk=None):
    r.put(sprite, tx, ty, dx=dx, use='shop', label=label)
    r.objs[-1]['properties'].append({'name': 'shop', 'type': 'string', 'value': shop})
    if clerk: r.spawn(clerk[0], clerk[1], clerk[2])

def cooperative():  # D-203 animals and feed counter, D-205 bank window, a bench to wait on
    r = Room('cooperative', 12, 8, wall='green', floor='wood', door_x=5)
    r.window(1); r.window(9)
    counter(r, 'interior/counter-shop', 2, 4, 'COOP_ANIMALS', 'animals and feed counter', dx=0, clerk=('clerk-animals', 3 * 16 + 8, 2 * 16 + 12))
    counter(r, 'interior/counter-shop', 7, 4, 'COOP_BANK', 'bank window', dx=0, clerk=('clerk-bank', 8 * 16 + 8, 2 * 16 + 12))
    r.put('interior/barrel', 1, 6, dx=2, label='feed bin'); r.put('interior/barrel', 2, 6, dx=2, label='feed bin')
    r.put('interior/chair-wood', 8, 6, dx=2, label='chair'); r.put('interior/chair-wood', 9, 6, dx=0, label='chair')
    r.put('interior/plant', 10, 6, dx=2, label='plant')
    link(r, 'village-v1', 'coop-door'); return r

def market():  # D-104 wholesale market: produce shelves on the back wall, the trading counter in the middle
    r = Room('market', 10, 8, wall='teal', floor='planks', door_x=4)
    r.put('interior/shelf-veggie', 1, 2, dx=0, label='vegetable shelf'); r.put('interior/shelf-fruit', 6, 2, dx=0, label='meat shelf'); r.window(4)
    counter(r, 'interior/counter-u', 3, 5, 'WHOLESALE_MARKET', 'market counter', dx=0, clerk=('clerk', 5 * 16, 4 * 16 + 4))
    r.put('interior/barrel', 1, 6, dx=0, label='crate'); r.put('interior/barrel', 8, 6, dx=0, label='crate')
    link(r, 'village-v1', 'market-door'); return r

def eatery():  # Mel's eatery (CTL-606, D-1301): the order counter with Mel behind it, the stove, two tables
    r = Room('eatery', 10, 8, wall='green', floor='wood', door_x=4)
    r.window(1); r.window(7)
    r.put('interior/kitchen-stove', 1, 2, dx=4, label='stove'); r.put('interior/cabinet-wall', 7, 2, dx=3, label='shelf')
    counter(r, 'interior/counter-shop', 3, 4, 'EATERY', 'counter', dx=8, clerk=('clerk', 5 * 16, 2 * 16 + 12))
    r.put('interior/table-wood', 2, 6, label='table'); r.put('interior/chair-wood', 1, 6, dx=2, label='chair')
    r.put('interior/table-wood', 6, 6, label='table'); r.put('interior/chair-wood', 8, 6, dx=1, label='chair')
    link(r, 'village-v1', 'eatery-door'); return r

def village_hall():  # D-1401/D-1402: the Chief's desk at the back, the council table, benches for the public
    r = Room('village-hall', 14, 9, wall='teal', floor='parquet', door_x=6)
    r.window(1); r.window(4); r.window(8); r.window(11)
    r.put('interior/counter-shop', 5, 3, dx=8, use='chief-desk', label="Chief's desk")
    r.spawn('chief', 6 * 16 + 16, 2 * 16 + 10)   # behind the desk, where the Chief (or you, in office) stands
    # CTL-871: an aisle in front of the desk (columns 6-7) and a way past the board (columns 2-3) to the back of the
    # room and the records shelf; gen_hall_aisle.py patched the map to this without the packs.
    for tx in (4, 8, 10):
        r.put('interior/table-wood', tx, 4, dx=0, use='council' if tx == 10 else None, label='council table')
    for tx in (4, 5, 8, 9, 10, 11):
        r.put('interior/chair-wood', tx, 5, dx=10, label='councilor seat')
    for ty in (6, 7):
        for tx in (2, 3, 9, 10):
            r.put('interior/chair-wood', tx, ty, dx=2, label='public seat')
    r.put('interior/plant', 1, 3, dx=0, label='plant'); r.put('interior/plant', 12, 3, dx=0, label='plant')
    # CTL-806: the records shelf is the Village Fund's (D-1104: Sell and Donate tabs).
    r.put('interior/cabinet-wall', 10, 2, dx=4, use='fund', label='records shelf')
    # CTL-823: the marketplace board on the west wall comes from gen_board.py (placeholder art the pack lacks):
    # run it after this script.
    link(r, 'village-v1', 'hall-door'); return r

if __name__ == '__main__':
    for room in (house_1(), house_2(), house_3(), hardware_store(), cooperative(), market(), eatery(),
                 village_hall()): write(room, {'name': room.name, 'atlas': 'Assets/Atlas/v1'})
    os.makedirs(f'{OUT}/atlas', exist_ok=True)
    json.dump({'version': 1, 'grid': 16, 'sources': {'town': 'Packs (raw)/town full.zip → town full/'}, 'sprites': SPRITES},
              open(f'{OUT}/atlas/interior-v1.json', 'w'), indent=1)
