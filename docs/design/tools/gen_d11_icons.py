# Draws the D11 icons (our own art, pack palette, dark outline like the item icons) and appends them to the our-art
# sheet as a new row under v6: the collection book app (a book with a star) and the camera (photo mode).
# Usage: python3 -I gen_d11_icons.py <our-art-v6.png> <out-dir>
#   writes <out-dir>/our-art-v7.png, <out-dir>/d11-v7.json (the new rects) and d11-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v6 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'g': (124, 201, 90), 'G': (78, 140, 60), 'y': (242, 193, 78), 'Y': (196, 140, 50),
     'c': (242, 230, 201), 'C': (201, 180, 138), 'w': (122, 74, 42), 'W': (90, 54, 34), 's': (150, 150, 160),
     'S': (100, 100, 112), 'b': (90, 155, 224), 'B': (56, 104, 168)}

def grid(rows):
    g = [['.'] * 16 for _ in range(16)]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.': g[y][x] = ch
    return g

BOOK = grid([  # a green book with a gold star and cream pages on the right edge
    "................",
    "..oooooooooooo..",
    "..oGgggggggggoo.",
    "..oGgggggggggoco",
    "..oGgggyygggoco.",
    "..oGggyyyyggoco.",
    "..oGgyyyyyygoco.",
    "..oGggyyyyggoco.",
    "..oGggyggyggoco.",
    "..oGgggggggggoco",
    "..oGgggggggggoco",
    "..oGgggggggggoco",
    "..oGGGGGGGGGGoco",
    "..ooooooooooooco",
    "...occccccccccco",
    "....oooooooooooo"])

CAMERA = grid([  # a brown camera with a blue lens and a flash
    "................",
    "................",
    "....oooo....oo..",
    "...owwwwo..ocyo.",
    ".oooooooooooooo.",
    "ocCCCCCCCCCCCCCo",
    "owwwwoooooowwwwo",
    "owwwobbbbbbowwwo",
    "owwwobBccbBowwwo",
    "owwwobBcbbBowwwo",
    "owwwobBBBBBowwwo",
    "owwwwobbbbowwwwo",
    "oWWWWWooooWWWWWo",
    ".oooooooooooooo.",
    "................",
    "................"])

ART = [('Icon/Collection', BOOK), ('Icon/Camera', CAMERA)]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v6 = Image.open(src).convert('RGBA'); y0 = v6.height; h = 16
    sheet = Image.new('RGBA', (v6.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v6, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': 16, 'h': 16}; x0 += 16
    sheet.save(f'{out}/our-art-v7.png'); json.dump(rects, open(f'{out}/d11-v7.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (200, 170, 120, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/d11-preview.png')
