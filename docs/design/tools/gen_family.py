# Draws the family art the packs don't have (our own art, pack palette, dark outline like the animals) and appends it
# to the our-art sheet as a new row under v15. D-1304 (v16): a sitting cat and a sitting dog (16 x 16, the starting
# pets), a round pet bed (16 x 16), a pet treat (16 x 16, the item that brings a stray pet home), and a crib with a
# baby (32 x 24, the baby stage at home).
# Usage: python3 -I gen_family.py <our-art-v15.png> <out-dir>
#   writes <out-dir>/our-art-v16.png, <out-dir>/family-v16.json (the new rects) and family-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v15 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'k': (90, 84, 92), 'K': (140, 134, 140), 'g': (230, 160, 80), 'G': (196, 120, 60),
     'w': (255, 248, 235), 'p': (232, 140, 150), 'n': (40, 30, 30), 'b': (150, 100, 60), 'B': (110, 70, 42),
     'r': (200, 72, 60), 'R': (150, 48, 44), 'c': (242, 230, 201), 'y': (242, 193, 78), 'l': (176, 120, 72),
     's': (247, 205, 170), 'u': (150, 200, 230), 'U': (110, 150, 210)}

def fix(rows, w):
    return [r.ljust(w, '.')[:w] for r in rows]

CAT = fix([
    "................",
    "..o...o.........",
    ".oKo.oKo........",
    ".oKKoKKo........",
    ".oKnKnKo........",
    ".oKKpKKo........",
    "..oKKKo.........",
    "..oKKKKo........",
    ".oKKKKKKo.......",
    ".oKKwKKKo...oo..",
    ".oKKwKKKKo.oKo..",
    ".oKKwKKKKKoKo...",
    ".oKKKKKKKKKo....",
    ".oKoKoooKoo.....",
    "..o.o...o.......",
    "................"], 16)

DOG = fix([
    "................",
    "................",
    "..oo...oo.......",
    ".oGgoooggo......",
    ".oGgggggGo......",
    "..oggngnggo.....",
    "..ogwwwwgo......",
    "..oggwnwgo......",
    "...ogggggo......",
    "..oggggggo...o..",
    ".oggwwggggo.ogo.",
    ".oggwwgggggogo..",
    ".oggwwggggggo...",
    ".oGgoGooGgGo....",
    "..oo.o..o.o.....",
    "................"], 16)

BED = fix([
    "................",
    "................",
    "................",
    "................",
    "................",
    "....oooooooo....",
    "..oorrrrrrrroo..",
    ".orrcccccccccro.",
    "orcccccccccccRro",
    "orccccccccccRRro",
    "orRccccccccRRRro",
    ".orRRRRRRRRRRro.",
    "..oorrrrrrrroo..",
    "....oooooooo....",
    "................",
    "................"], 16)

TREAT = fix([
    "................",
    "................",
    "................",
    "................",
    ".......oooo.....",
    ".....oolllloo...",
    "..o.olllllllo...",
    ".olollbllblllo..",
    ".ollllllllllllo.",
    ".olollbllblllo..",
    "..o.olllllllo...",
    ".....oolllloo...",
    ".......oooo.....",
    "................",
    "................",
    "................"], 16)

CRIB = fix([
    "................................",
    "................................",
    ".oo..........................oo.",
    ".obo........................obo.",
    ".obooooooooooooooooooooooooooob.",
    ".obbbbbbbbbbbbbbbbbbbbbbbbbbbbb.",
    ".obob.b.b.b.b.b.b.b.b.b.b.b.bbo.",
    ".obob.b.b.b.b.b.b.b.b.b.b.b.bbo.",
    ".obob.b.oooob.b.b.b.b.b.b.b.bbo.",
    ".obobobossssoouuuuuuuuuuuuuubbo.",
    ".obobooswsswsouuuuuuuuuuuuuubbo.",
    ".obobosssspssouUUuuuUUuuuUUubbo.",
    ".obobccossssoccuuuuuuuuuuuuubbo.",
    ".obobccccccccccuuuuuuuuuuuuubbo.",
    ".obbbbbbbbbbbbbbbbbbbbbbbbbbbbo.",
    ".oBBBBBBBBBBBBBBBBBBBBBBBBBBBBo.",
    ".obo........................obo.",
    ".obo........................obo.",
    ".ooo........................ooo.",
    "................................",
    "................................",
    "................................",
    "................................",
    "................................"], 32)

ART = [('Pet/Cat', CAT), ('Pet/Dog', DOG), ('Furniture/Pet bed', BED), ('Item/Pet treat', TREAT),
       ('Furniture/Crib (baby)', CRIB)]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v15 = Image.open(src).convert('RGBA'); y0 = v15.height; h = 24
    sheet = Image.new('RGBA', (v15.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v15, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        w = len(g[0]); assert all(len(r) == w for r in g), name
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': w, 'h': len(g)}; x0 += w
    sheet.save(f'{out}/our-art-v16.png'); json.dump(rects, open(f'{out}/family-v16.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (201, 180, 138, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/family-preview.png')
