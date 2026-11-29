# Draws the museum art the packs don't have (our own art, pack palette, dark outline like the item icons) and appends
# it to the our-art sheet as a new row under v11. D-1202 (v12): the display case (32 x 24), the Hall of Fame wall
# (48 x 32), the museum icon and the four set rewards (straw hat, fishing hat, miner's helmet, leather apron).
# Usage: python3 -I gen_museum.py <our-art-v11.png> <out-dir>
#   writes <out-dir>/our-art-v12.png, <out-dir>/museum-v12.json (the new rects) and museum-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v11 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (122, 74, 42), 'W': (90, 54, 34), 'l': (176, 120, 72), 'c': (242, 230, 201),
     'C': (201, 180, 138), 'g': (190, 226, 230), 'G': (150, 196, 204), 'y': (242, 193, 78), 'Y': (255, 236, 160),
     'k': (196, 140, 40), 's': (150, 150, 160), 'S': (100, 100, 112), 'b': (90, 155, 224), 'B': (60, 110, 180),
     'r': (200, 72, 60), 'R': (150, 50, 44), 'n': (140, 90, 60), 'N': (104, 64, 44), 'm': (230, 210, 160)}

def fix(rows, w):
    return [r.ljust(w, '.')[:w] for r in rows]

CASE = fix([  # a glass display case on a wooden stand, a find inside (32 x 24)
    "................................",
    "..oooooooooooooooooooooooooooo..",
    "..oggggggggggggggggggggggggggo..",
    "..ogGggggggggggggggggggggggggo..",
    "..ogGgggggggggggggggggggggGggo..",
    "..oggggggggggoooooggggggggGggo..",
    "..ogggggggggoyyYyyoggggggggggo..",
    "..oggggggggoyyyyyyyogggggggggo..",
    "..ogggggggggoyyyyyoggggggggggo..",
    "..oggggggggggooooogggggggggggo..",
    "..ommmmmmmmmmmmmmmmmmmmmmmmmmo..",
    "..oooooooooooooooooooooooooooo..",
    ".oooooooooooooooooooooooooooooo.",
    ".ollllllllllllllllllllllllllllo.",
    ".owwwwwwwwwwwwwwwwwwwwwwwwwwwwo.",
    ".oooooooooooooooooooooooooooooo.",
    "..owwo..................owwo",
    "..owwo..................owwo",
    "..owwo..................owwo",
    "..owwo..................owwo",
    "..owwo..................owwo",
    "..oWWo..................oWWo",
    "..oooo..................oooo",
    ""], 32)
WALL = fix([  # the Hall of Fame: a wooden board with a sign and rows of brass plaques (48 x 32)
    "................................................",
    "....oooooooooooooooooooooooooooooooooooooooo....",
    "....orrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrro....",
    "....orRRrrcccccccccccccccccccccccccccrrRRrro....",
    "....orrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrro....",
    "....oooooooooooooooooooooooooooooooooooooooo....",
    "..oooooooooooooooooooooooooooooooooooooooooooo..",
    "..onnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnno..",
    "..onooooooonnooooooonnooooooonnooooooonnnnnnno..",
    "..onoyyyyyonnoyyyyyonnoyyyyyonnoyyyyyonnnnnnno..",
    "..onoyoooyonnoyoooyonnoyoooyonnoyoooyonnnnnnno..",
    "..onoyyyyyonnoyyyyyonnoyyyyyonnoyyyyyonnnnnnno..",
    "..onooooooonnooooooonnooooooonnooooooonnnnnnno..",
    "..onnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnno..",
    "..onooooooonnooooooonnoooooooonnnnnnnnnnnnnnno..",
    "..onoyyyyyonnoyyyyyonnoNNNNNonnnnnnnnnnnnnnnno..",
    "..onoyoooyonnoyoooyonnoNNNNNonnnnnnnnnnnnnnnno..",
    "..onoyyyyyonnoyyyyyonnoNNNNNonnnnnnnnnnnnnnnno..",
    "..onooooooonnooooooonnoooooooonnnnnnnnnnnnnnno..",
    "..onnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnnno..",
    "..oNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNNo..",
    "..oooooooooooooooooooooooooooooooooooooooooooo..",
    "....owwo................................owwo....",
    "....owwo................................owwo....",
    "....owwo................................owwo....",
    "....owwo................................owwo....",
    "....owwo................................owwo....",
    "....owwo................................owwo....",
    "....oWWo................................oWWo....",
    "...oooooo..............................oooooo...",
    "................................................",
    "................................................"], 48)

MUSEUM = fix([  # a small building with columns and a pediment (the museum app and map icon)
    "................", ".......oo.......", ".....oocco......", "...oocccccoo....",
    ".oocccccccccoo..", "oooooooooooooo..", ".ocoocoocoocoo..", ".ocoocoocoocoo..",
    ".ocoocoocoocoo..", ".ocoocoocoocoo..", ".ocoocoocoocoo..", "oooooooooooooo..",
    "oCCCCCCCCCCCCo..", "oooooooooooooo..", "................", "................"], 16)

STRAW = fix([  # straw hat with a red band
    "................", "................", "................", ".....oooooo.....",
    "....oYyyyyyo....", "....oyyyyyyo....", "....orrrrrro....", ".ooooyyyyyyoooo.",
    "oYyyyyyyyyyyyyyo", "oyyyyyyyyyyyyyyo", ".oooooooooooooo.", "................",
    "................", "................", "................", "................"], 16)

FISHING = fix([  # a blue bucket hat with a lure
    "................", "................", "................", ".....oooooo.....",
    "....obbbbbbo....", "...obbbbbbbbo...", "...obbbbbbbbor..", "...oBBBBBBBBoro.",
    "..oooooooooooo..", ".obbbbbbbbbbbbo.", ".oooooooooooooo.", "................",
    "................", "................", "................", "................"], 16)

HELMET = fix([  # a miner's helmet with a lamp
    "................", "................", "................", ".....oooooo.....",
    "....oSsssssso...", "...oSsoYyosso...", "...oSsoyyosso...", "...osssooossso..",
    "..osssssssssso..", ".oooooooooooooo.", ".oSSSSSSSSSSSSo.", ".oooooooooooooo.",
    "................", "................", "................", "................"], 16)

APRON = fix([  # a leather apron with a pocket
    "................", ".....o....o.....", "....o......o....", "....oooooooo....",
    "....onnnnnno....", "....onnnnnno....", "...onnnnnnnno...", "...onnoooonno...",
    "...onnoNNonno...", "...onnoooonno...", "...onnnnnnnno...", "...onnnnnnnno...",
    "...oNNNNNNNNo...", "...oooooooooo...", "................", "................"], 16)

ART = [('Prop/Display case', CASE), ('Prop/Hall of Fame', WALL), ('Icon/Museum', MUSEUM),
       ('Cosmetic/Straw hat', STRAW), ('Cosmetic/Fishing hat', FISHING), ('Cosmetic/Miner helmet', HELMET),
       ('Cosmetic/Leather apron', APRON)]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v11 = Image.open(src).convert('RGBA'); y0 = v11.height; h = 32
    sheet = Image.new('RGBA', (v11.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v11, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        w = len(g[0]); assert all(len(r) == w for r in g), name
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': w, 'h': len(g)}; x0 += w
    sheet.save(f'{out}/our-art-v12.png'); json.dump(rects, open(f'{out}/museum-v12.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (176, 140, 96, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/museum-preview.png')
