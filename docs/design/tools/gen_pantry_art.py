# Draws the CTL-925 pantry art (the dishes and pantry goods of CTL-924) in gen_braised_pork.py's style (pack palette, dark
# outline, 16 x 16): Dish/Sweet rice cake, Dish/Seafood platter, Item/Coconut milk, Item/Sugar. Appends them to the our-art
# sheet as a new row under v29 (v30), side by side from x 0.
# Usage: python3 -I gen_pantry_art.py <our-art-v29.png> <our-art-v29.json> <out-dir>
#   writes <out-dir>/our-art-v30.png and <out-dir>/our-art-v30.json (earlier rects unchanged, a note line added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v29 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (242, 242, 236), 'W': (210, 210, 200), 'n': (176, 120, 72), 'N': (122, 74, 42),
     'd': (92, 52, 34), 'k': (230, 150, 70), 'g': (110, 160, 80), 'G': (76, 122, 62), 'p': (240, 170, 190),
     'e': (210, 120, 90), 'y': (240, 224, 168), 'B': (90, 130, 170), 's': (200, 216, 226), 'S': (150, 176, 196)}

def fix(rows):
    assert all(len(r) <= 16 for r in rows), rows
    rows = [r.ljust(16, '.')[:16] for r in rows]
    rows += ['.' * 16] * (16 - len(rows))
    assert len(rows) == 16
    return rows

def put(rows, x, y, art):  # overlays art (a list of strings, '.' = keep) onto rows at x, y
    rows = [list(r) for r in rows]
    for dy, line in enumerate(art):
        for dx, c in enumerate(line):
            if c != '.': rows[y + dy][x + dx] = c
    return [''.join(r) for r in rows]

SWEET_RICE_CAKE = fix([  # a caramel-topped sticky rice slice on a banana leaf
    "", "", "",
    "...oooooooooo...",
    "...oNNdNNNdNo...",
    "...oNkNNdNkNo...",
    "...oNdNNNNdNo...",
    "...oooooooooo...",
    ".ogoyyyyyyyyogo.",
    ".ogoyWyyWyyWogo.",
    ".oggoooooooogGo.",
    ".oggGggggGgggGo.",
    "..oggggggggggo..",
    "...oooooooooo..."])

plate = fix([
    "", "", "",
    "....oooooooo....",
    "..oowwwwwwwwoo..",
    ".owwwwwwwwwwwwo.",
    "owwwwwwwwwwwwwwo",
    "owwwwwwwwwwwwwwo",
    "owwwwwwwwwwwwwwo",
    "owwwwwwwwwwwwwWo",
    ".owwwwwwwwwwwWo.",
    ".oWWWWWWWWWWWWo.",
    "..ooWWWWWWWWoo..",
    "....oooooooo...."])
plate = put(plate, 4, 5, [  # round scad: blue back, silver belly, tail to the right
    "..oBBBBo.o",
    ".oBosssBBo",
    "..oSSSSo.o"])
plate = put(plate, 2, 8, [  # crab: claws up, red shell, legs
    "oe....eo",
    ".oeeeeo.",
    "oeeeeeeo",
    ".o.oo.o."])
SEAFOOD_PLATTER = put(plate, 10, 8, [  # squid: pink cone, tentacles down
    ".op.",
    "oppo",
    "opwo",
    "o.o."])

COCONUT_MILK = fix([  # a small can: coconut on a white label between blue bands
    "", "",
    "....oooooooo....",
    "....owwwwwWo....",
    "....oBBBBBBo....",
    "....owwgGwwo....",
    "....owddddwo....",
    "....owdwwdWo....",
    "....owddddWo....",
    "....owwddwWo....",
    "....oBBBBBBo....",
    "....owwwwwWo....",
    "....oooooooo...."])

SUGAR = fix([  # a burlap sack, mouth open on a heap of white grains, a label on the front
    "", "",
    ".....oooooo.....",
    "...owwWwwWwwo...",
    "...onnnnnnnno...",
    "..onnnnnnnnnno..",
    "..onnnnnnnnnno..",
    "..onnwwwwwwnno..",
    "..onnwBBBBwnno..",
    "..onnwwwwwwnno..",
    "..onnnnnnnnnno..",
    "..oNnnnnnnnnNo..",
    "..oNNNNNNNNNNo..",
    "...oooooooooo..."])

PIECES = [('Dish/Sweet rice cake', SWEET_RICE_CAKE), ('Dish/Seafood platter', SEAFOOD_PLATTER),
          ('Item/Coconut milk', COCONUT_MILK), ('Item/Sugar', SUGAR)]

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA'); y0 = base.height
    sheet = Image.new('RGBA', (base.width, y0 + 16), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    for i, (name, rows) in enumerate(PIECES):
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((i * 16 + x, y0 + y), C[c] + (255,))
    new = v + 1
    sheet.save(f'{out}/our-art-v{new}.png')
    data = dict(old); data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['note'] = old['note'] + (f' v{new} adds the CTL-925 pantry art (Dish/Sweet rice cake, Dish/Seafood platter, '
                                  f'Item/Coconut milk, Item/Sugar, 16 x 16; drawn by docs/design/tools/gen_pantry_art.py) '
                                  f'in a row under v{v} at y {y0}; earlier rects are unchanged.')
    data['sprites'] = dict(old['sprites'])
    for i, (name, _) in enumerate(PIECES): data['sprites'][name] = {'x': i * 16, 'y': y0, 'w': 16, 'h': 16}
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
