# Draws the D-1101 fishing art the packs don't have (our own art, pack palette, dark outline like the item icons) and
# appends it to the our-art sheet as a new row under v7: the small bangka (a Filipino outrigger canoe, seen from
# above, 32 x 16), the crab trap and the bait tin (16 x 16 icons), and the bite mark over the bobber (8 x 12).
# Usage: python3 -I gen_fishing.py <our-art-v7.png> <out-dir>
#   writes <out-dir>/our-art-v8.png, <out-dir>/fishing-v8.json (the new rects) and fishing-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v7 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (122, 74, 42), 'W': (90, 54, 34), 'l': (176, 120, 72), 'c': (242, 230, 201),
     'C': (201, 180, 138), 'r': (200, 72, 60), 'b': (90, 155, 224), 'B': (56, 104, 168), 's': (150, 150, 160),
     'S': (100, 100, 112), 'p': (230, 120, 170), 'P': (180, 80, 120), 'y': (242, 193, 78)}

def grid(rows, w, h):
    g = [['.'] * w for _ in range(h)]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.': g[y][x] = ch
    return g

BANGKA = grid([  # top view: a slim hull with a red stripe, two bamboo outrigger arms and floats
    "................................",
    "..oooooooooooooooooooooooooooo..",
    "..occcccccccccccccccccccccccco..",
    "..oooooooooooooooooooooooooooo..",
    ".......oo..............oo.......",
    ".......oo..............oo.......",
    "....ooooooooooooooooooooooooo...",
    "..oowwwwwwwwwwwwwwwwwwwwwwwwwoo.",
    ".owwrrrrrrrrrrrrrrrrrrrrrrrrrrwo",
    ".owwllllllllllllllllllllllllllwo",
    "..oowwwwwwwwwwwwwwwwwwwwwwwwwoo.",
    "....ooooooooooooooooooooooooo...",
    ".......oo..............oo.......",
    "..oooooooooooooooooooooooooooo..",
    "..occcccccccccccccccccccccccco..",
    "..oooooooooooooooooooooooooooo.."], 32, 16)

TRAP = grid([  # a woven bamboo crab trap with a rope
    ".......oo.......",
    "......oCCo......",
    ".......oo.......",
    ".......oo.......",
    "...oooooooooo...",
    "..owlwlwlwlwlo..",
    ".owWwWwWwWwWwWo.",
    ".olwlwlwlwlwlwo.",
    ".owWwWoooWwWwWo.",
    ".olwlwo.owlwlwo.",
    ".owWwWoooWwWwWo.",
    ".olwlwlwlwlwlwo.",
    ".owWwWwWwWwWwWo.",
    "..oWWWWWWWWWWo..",
    "...oooooooooo...",
    "................"], 16, 16)

BAIT = grid([  # a tin of worms
    "................",
    "....pp..........",
    "...pPpp...pp....",
    "..pp..pp.pPpp...",
    "..p....ppp..p...",
    ".oooooooooooooo.",
    ".osssssssssssso.",
    ".oSSSSSSSSSSSSo.",
    ".osssssssssssso.",
    ".osssyyyyyyssso.",
    ".osssyooooysssso",
    ".osssyyyyyyssso.",
    ".osssssssssssso.",
    ".oSSSSSSSSSSSSo.",
    "..oooooooooooo..",
    "................"], 16, 16)

BITE = grid([  # "!" over the bobber when a fish bites
    "..oooo..",
    ".oyyyyo.",
    ".oyyyyo.",
    ".oyyyyo.",
    "..oyyo..",
    "..oyyo..",
    "..oyyo..",
    "...oo...",
    "..oooo..",
    "..oyyo..",
    "..oooo..",
    "........"], 8, 12)

ART = [('Prop/Bangka', BANGKA), ('Icon/Crab trap', TRAP), ('Icon/Bait', BAIT), ('Mark/Bite', BITE)]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v7 = Image.open(src).convert('RGBA'); y0 = v7.height; h = 16
    sheet = Image.new('RGBA', (v7.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v7, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': len(g[0]), 'h': len(g)}; x0 += len(g[0])
    sheet.save(f'{out}/our-art-v8.png'); json.dump(rects, open(f'{out}/fishing-v8.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (90, 155, 180, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/fishing-preview.png')
