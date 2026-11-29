# Draws the D-801 icons (our own art, pack palette, 16 x 16 with a dark outline like the pack's item icons) and
# appends them to the our-art sheet as a new row.
# Usage: python3 -I gen_icons.py <our-art-v2.png> <out-dir>
#   writes <out-dir>/our-art-v3.png, <out-dir>/icons-v3.json (the new rects) and icons-preview.png (8x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1 and v2 art).
import json, sys
from PIL import Image

SRC, OUT = sys.argv[1], sys.argv[2]
P = {
    'o': (59, 42, 38),     # outline
    'B': (122, 74, 42), 'b': (176, 115, 66), 'h': (201, 146, 96),   # wood dark, mid, highlight
    'y': (242, 193, 78), 'Y': (196, 140, 50),                       # brass, shade
    'c': (242, 230, 201), 'C': (201, 180, 138),                     # cream, shade
    'l': (201, 162, 122), 'd': (168, 121, 77), 'D': (122, 82, 54),  # burlap light, mid, dark
    'k': (230, 196, 92),                                            # corn
    'r': (200, 72, 60), 'R': (140, 46, 42),                         # red, shade
    'w': (250, 246, 236),                                           # white
}

def solid(mask):
    """Fill a boolean mask with a fill function and outline it (4-neighbour edge -> 'o')."""
    h, w = len(mask), len(mask[0])
    out = [['.'] * w for _ in range(h)]
    for y in range(h):
        for x in range(w):
            if mask[y][x]:
                edge = any(not (0 <= y + dy < h and 0 <= x + dx < w and mask[y + dy][x + dx])
                           for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                out[y][x] = 'o' if edge else '#'
    return out

def door():
    m = [[2 <= x <= 13 and 1 <= y <= 14 and not (y <= 2 and (x <= 3 or x >= 12)) for x in range(16)] for y in range(16)]
    g = solid(m)
    for y in range(16):
        for x in range(16):
            if g[y][x] == '#':
                g[y][x] = 'B' if x in (5, 10) or y in (7, 8) else ('h' if x == 3 else 'b')
    for x, y, c in [(10, 10, 'y'), (10, 11, 'Y')]: g[y][x] = c
    return g

def moon():
    m = [[(x - 7.5) ** 2 + (y - 8) ** 2 <= 36 and not ((x - 10.5) ** 2 + (y - 6) ** 2 <= 22) for x in range(16)] for y in range(16)]
    g = solid(m)
    for y in range(16):
        for x in range(16):
            if g[y][x] == '#': g[y][x] = 'C' if x + y > 15 else 'c'
    for x, y in [(12, 2), (13, 11), (14, 5)]: g[y][x] = 'y'
    return g

def egg():
    m = [[((x - 7.5) / 5.0) ** 2 + ((y - 8.5 - (0 if y > 8 else 0)) / (6.5 if y <= 8 else 5.5)) ** 2 <= 1 for x in range(16)] for y in range(16)]
    g = solid(m)
    for y in range(16):
        for x in range(16):
            if g[y][x] == '#': g[y][x] = 'C' if x > 9 and y > 8 else ('w' if (x, y) in ((5, 5), (5, 6), (6, 4)) else 'c')
    return g

def feed():  # a burlap feed sack with corn spilling at the top
    m = [[(3 <= x <= 12 and 4 <= y <= 14) or (5 <= x <= 10 and 2 <= y <= 3) for x in range(16)] for y in range(16)]
    for y in (13, 14):
        for x in (3, 12): m[y][x] = y == 13
    g = solid(m)
    for y in range(16):
        for x in range(16):
            if g[y][x] == '#': g[y][x] = 'D' if y == 5 else ('d' if x > 9 else 'l')
    for x, y in [(6, 2), (8, 2), (7, 3), (9, 3)]: g[y][x] = 'k'
    for x, y in [(6, 9), (7, 9), (8, 9), (9, 9), (7, 10), (8, 10)]: g[y][x] = 'D'   # a stamp on the sack
    return g

def request():  # speech bubble with "!" (an NPC has a request for you)
    m = [[((x - 7.5) / 7.0) ** 2 + ((y - 6) / 5.5) ** 2 <= 1 or (6 <= x <= 8 and 11 <= y <= 13 - (x - 6)) for x in range(16)] for y in range(16)]
    g = solid(m)
    for y in range(16):
        for x in range(16):
            if g[y][x] == '#': g[y][x] = 'C' if y >= 9 else 'c'
    for y in range(2, 7): g[y][7] = 'r'; g[y][8] = 'R'
    g[8][7] = 'r'; g[8][8] = 'R'
    return g

# Collect uses the pack's Icon/Egg (Cozy Farm items), so no egg here; egg() stays as a fallback sketch.
ICONS = [('Icon/Door', door()), ('Icon/Moon', moon()), ('Icon/Feed', feed()), ('Mark/Request', request())]

if __name__ == '__main__':
    v2 = Image.open(SRC).convert('RGBA'); row_y = v2.height
    sheet = Image.new('RGBA', (max(v2.width, 16 * len(ICONS)), row_y + 16), (0, 0, 0, 0)); sheet.alpha_composite(v2, (0, 0))
    rects = {}
    for i, (name, g) in enumerate(ICONS):
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((i * 16 + x, row_y + y), P[c] + (255,))
        rects[name] = {'x': i * 16, 'y': row_y, 'w': 16, 'h': 16}
    sheet.save(f'{OUT}/our-art-v3.png'); json.dump(rects, open(f'{OUT}/icons-v3.json', 'w'), indent=1)
    prev = sheet.crop((0, row_y, 16 * len(ICONS), row_y + 16)); bg = Image.new('RGBA', prev.size, (200, 170, 120, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 8, prev.height * 8), Image.NEAREST).save(f'{OUT}/icons-preview.png')
