# Draws the smelting and jewelry art the packs don't have (our own art, pack palette, dark outline like the item
# icons) and appends it to the our-art sheet as a new row under v10. D-1104 (v11): the five bars (copper, iron, steel,
# silver, gold), the copper ring, the engagement ring, the wedding bands, the donor plaque and the anvil.
# Usage: python3 -I gen_smelt.py <our-art-v10.png> <out-dir>
#   writes <out-dir>/our-art-v11.png, <out-dir>/smelt-v11.json (the new rects) and smelt-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v10 art).
import json, sys
from PIL import Image

O = (59, 42, 38)
BARS = {  # light, mid, dark for each metal
    'Copper': ((240, 160, 110), (209, 124, 82), (158, 94, 74)),
    'Iron': ((170, 176, 182), (120, 128, 136), (82, 88, 96)),
    'Steel': ((206, 214, 226), (150, 162, 180), (100, 110, 128)),
    'Silver': ((236, 240, 244), (196, 204, 212), (140, 150, 160)),
    'Gold': ((255, 236, 160), (242, 193, 78), (196, 140, 40)),
}

INGOT = [  # a bar seen from above at an angle: top face (l), front face (m), side (d)
    "................", "................", "................", "................",
    ".....oooooooo...", "....olllllllo...", "...olllllllldo..", "..ollllllllldo..",
    ".ooooooooooodo..", ".ommmmmmmmmmodo.", ".ommmmmmmmmmoo..", ".ommmmmmmmmmo...",
    ".oooooooooooo...", "................", "................", "................"]

C = {'o': O, 'w': (122, 74, 42), 'W': (90, 54, 34), 'l': (176, 120, 72), 'c': (242, 230, 201),
     's': (150, 150, 160), 'S': (100, 100, 112), 'y': (242, 193, 78), 'Y': (255, 236, 160), 'G': (196, 140, 40),
     'k': (209, 124, 82), 'K': (158, 94, 74), 'p': (176, 92, 209), 'P': (232, 171, 235), 'v': (196, 204, 212),
     'V': (236, 240, 244), 'g': (100, 100, 112)}

def grid(rows):
    w = len(rows[0]); assert all(len(r) == w for r in rows), rows
    return [list(r) for r in rows]

COPPER_RING = grid([  # a plain copper band with a small quartz

    "................", "................", "......oooo......", ".....occcco.....",
    "......oooo......", ".....okkkko.....", "....okooooko....", "...oko....oko...",
    "...oko....oko...", "...oko....oko...", "....okooooko....", ".....okkkko.....",
    "......oooo......", "................", "................", "................"])

ENGAGEMENT = grid([  # a silver band with an amethyst
    "................", "......oooo......", ".....oPPpo......", ".....opppo......",
    "......oooo......", ".....ovvvvo.....", "....ovooooVo....", "...ovo....ovo...",
    "...ovo....ovo...", "...ovo....ovo...", "....ovooooVo....", ".....ovvvvo.....",
    "......oooo......", "................", "................", "................"])

BANDS = grid([  # two gold bands, overlapping
    "................", "................", "................", "...oooo.........",
    "..oyyyyo.oooo...", ".oyoooYoyyyyo...", ".oyo.oyyooooYo..", ".oyo.oyo...oyo..",
    ".oyo.oyo...oyo..", "..oyyyyoo..oyo..", "...oooooyooYo...", ".......oyyyyo...",
    "........oooo....", "................", "................", "................"])

PLAQUE = grid([  # a small bronze plaque on a post: lines of names
    "................", ".oooooooooooooo.", ".oGGGGGGGGGGGGo.", ".oGyyyyyyyyyyGo.",
    ".oGyooooooooyGo.", ".oGyyyyyyyyyyGo.", ".oGyoooooyyyyGo.", ".oGyyyyyyyyyyGo.",
    ".oGyooooooyyyGo.", ".oGGGGGGGGGGGGo.", ".oooooooooooooo.", "......owwo......",
    "......owwo......", "......owwo......", ".....oooooo.....", "................"])

ANVIL = grid([  # an anvil on a stump
    "................", "................", "................", ".ooooooooooooo..",
    "oSsssssssssssso.", ".ooSsssssssooo..", "...oSssssso.....", "....oSssso......",
    "...oSSSSSSo.....", "..oooooooooo....", "..owwlwwlwwo....", "..owwlwwlwwo....",
    "..oWWWWWWWWo....", "..oooooooooo....", "................", "................"])

def bar(metal):
    l, m, d = BARS[metal]
    pal = {'o': O, 'l': l, 'm': m, 'd': d}
    return [[pal[c] if c != '.' else None for c in row] for row in INGOT]

def coloured(g):
    return [[C[c] if c != '.' else None for c in row] for row in g]

ART = [(f'Item/{m} bar', bar(m)) for m in BARS] + [
    ('Item/Copper ring', coloured(COPPER_RING)), ('Item/Engagement ring', coloured(ENGAGEMENT)),
    ('Item/Wedding bands', coloured(BANDS)), ('Prop/Plaque', coloured(PLAQUE)), ('Icon/Anvil', coloured(ANVIL))]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v10 = Image.open(src).convert('RGBA'); y0 = v10.height; h = 16
    sheet = Image.new('RGBA', (v10.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v10, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c: sheet.putpixel((x0 + x, y0 + y), c + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': len(g[0]), 'h': len(g)}; x0 += len(g[0])
    sheet.save(f'{out}/our-art-v11.png'); json.dump(rects, open(f'{out}/smelt-v11.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (176, 140, 96, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/smelt-preview.png')
