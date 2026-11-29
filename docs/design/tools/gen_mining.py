# Draws the mining art the packs don't have (our own art, pack palette, dark outline like the item icons) and appends
# it to the our-art sheet as a new row under v8. D-1102 (v9): the mine cart (¾ view, 24 x 16) and the quarry pass
# (a card with a pickaxe stamp, 16 x 16).
# Usage: python3 -I gen_mining.py <our-art-v8.png> <out-dir>
#   writes <out-dir>/our-art-v9.png, <out-dir>/mining-v9.json (the new rects) and mining-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v8 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (122, 74, 42), 'W': (90, 54, 34), 'l': (176, 120, 72), 'c': (242, 230, 201),
     'C': (201, 180, 138), 's': (150, 150, 160), 'S': (100, 100, 112), 'g': (110, 120, 110), 'G': (80, 90, 84),
     'r': (200, 72, 60), 'y': (242, 193, 78), 'b': (90, 155, 224)}

def grid(rows, w, h):
    g = [['.'] * w for _ in range(h)]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.': g[y][x] = ch
    return g

CART = grid([  # a wooden mine cart heaped with grey stone, iron bands, two wheels
    "........................",
    ".......oooooooooo.......",
    ".....oogGgGggGgGgoo.....",
    "....ogGggGgGGgGggGgo....",
    "..oooooooooooooooooooo..",
    "..osssssssssssssssssso..",
    "..owwwwwwwwwwwwwwwwwwo..",
    "..ollllllllllllllllllo..",
    "..owwwwwwwwwwwwwwwwwwo..",
    "..osssssssssssssssssso..",
    "..ollllllllllllllllllo..",
    "..owwwwwwwwwwwwwwwwwwo..",
    "...oooooooooooooooooo...",
    "....ooo..........ooo....",
    "...oSSSo........oSSSo...",
    "....ooo..........ooo...."], 24, 16)

PASS = grid([  # a cream pass card with a red band and a pickaxe stamp
    "................",
    "................",
    ".oooooooooooooo.",
    ".orrrrrrrrrrrro.",
    ".occcccccccccco.",
    ".occcooooooccco.",
    ".occoSSSSSSocco.",
    ".occcoooowoccco.",
    ".occccccowoccco.",
    ".occccccowoccco.",
    ".occccccowoccco.",
    ".oCCCCCCCwCCCCo.",
    ".oooooooooooooo.",
    "................",
    "................",
    "................"], 16, 16)

ART = [('Prop/Mine cart', CART), ('Icon/Quarry pass', PASS)]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v8 = Image.open(src).convert('RGBA'); y0 = v8.height; h = 16
    sheet = Image.new('RGBA', (v8.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v8, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': len(g[0]), 'h': len(g)}; x0 += len(g[0])
    sheet.save(f'{out}/our-art-v9.png'); json.dump(rects, open(f'{out}/mining-v9.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (176, 140, 96, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/mining-preview.png')
