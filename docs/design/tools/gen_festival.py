# Draws the D-901 festival art (our own art, pack palette, dark outline like the item icons) and appends it to
# the our-art sheet as a new row: bunting (a string of flags), a parol (the Filipino star lantern), the prize
# ribbon and a contest table banner.
# Usage: python3 -I gen_festival.py <our-art-v3.png> <out-dir> [v5]
#   writes <out-dir>/our-art-<ver>.png, <out-dir>/festival-<ver>.json (the new rects) and festival-preview.png (6x);
#   v5 (D-904) adds the festival buntings after the v4 pieces (same rects for those)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v3 art).
import json, sys
from PIL import Image

SRC, OUT = sys.argv[1], sys.argv[2]
O = (59, 42, 38)
C = {'o': O, 'r': (200, 72, 60), 'R': (140, 46, 42), 'y': (242, 193, 78), 'Y': (196, 140, 50),
     'b': (90, 155, 224), 'B': (56, 104, 168), 'g': (124, 201, 90), 'G': (78, 140, 60), 'c': (242, 230, 201),
     'C': (201, 180, 138), 'w': (122, 74, 42), 'p': (230, 120, 170)}

def canvas(w, h): return [['.'] * w for _ in range(h)]

def bunting():  # 48 x 12: a sagging string with six outlined flags in turn red, yellow, blue, green
    w, h = 48, 12; g = canvas(w, h)
    sag = lambda x: int(round(1 + 2.0 * (1 - ((x - 23.5) / 23.5) ** 2)))   # the string dips 2 px at the middle
    cols = ['r', 'y', 'b', 'g', 'r', 'y']
    for i, cx in enumerate(range(4, 48, 8)):          # flag centres 4, 12, ... 44
        top = sag(cx); mask = set()
        for dy in range(8):
            half = 3 - dy // 2
            if half < 0: break
            for dx in range(-half, half + 1): mask.add((cx + dx, top + dy))
        for (x, y) in mask:
            if not (0 <= x < w and 0 <= y < h): continue
            edge = any((x + ex, y + ey) not in mask for ex, ey in ((1, 0), (-1, 0), (0, 1)))
            g[y][x] = 'o' if edge else cols[i]
    for x in range(w):
        if g[sag(x)][x] == '.': g[sag(x)][x] = 'o'
    return g

def parol():  # 16 x 16: a five-point star lantern with tassels
    g = canvas(16, 16)
    rows = ["......oo......",
            ".....oyyo.....",
            ".....oyyo.....",
            "ooooooyyoooooo",
            "oyyyyyrryyyyyo",
            ".oyyyrrrryyyo.",
            "..oyyyrryyyo..",
            "...oyyyyyyo...",
            "...oyyoyyyo...",
            "..oyyo..oyyo..",
            "..oyo....oyo..",
            "..oo......oo..",
            ".....r..r.....",
            ".....r..r.....",
            "....r....r....",
            "..............",]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.': g[y][x + 1] = ch
    return g

def ribbon():  # 16 x 16: a blue rosette with two tails (first place)
    g = canvas(16, 16)
    rows = ["....oooooo......",
            "...obbbbbbo.....",
            "..obBbbbbBbo....",
            "..obbyyyybbo....",
            "..obbyccybbo....",
            "..obbyccybbo....",
            "..obbyyyybbo....",
            "..obBbbbbBbo....",
            "...obbbbbbo.....",
            "....oobboo......",
            "...obbobbo......",
            "...obbobbo......",
            "..obbo.obbo.....",
            "..obbo.obbo.....",
            "..ooo...ooo.....",
            "................",]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.': g[y][x + 1] = ch
    return g

def ribbon2(): return [[{'b': 'C', 'B': 'Y'}.get(c, c) for c in row] for row in ribbon()]   # second: silver-cream
def ribbon3(): return [[{'b': 'w', 'B': 'R', 'y': 'Y'}.get(c, c) for c in row] for row in ribbon()]   # third: bronze

def recolour(g, m): return [[m.get(c, c) for c in row] for row in g]
C.update({'o2': (238, 130, 60), 'G2': (60, 120, 70)})
# D-904: one bunting per festival mood (v5); the D-901 art keeps its rects, the new pieces follow on the same row
ART = [('Deco/Bunting', bunting()), ('Deco/Parol', parol()), ('Icon/Ribbon first', ribbon()),
       ('Icon/Ribbon second', ribbon2()), ('Icon/Ribbon third', ribbon3())]
if len(sys.argv) > 3 and sys.argv[3] == 'v5':
    ART += [('Deco/Bunting planting', recolour(bunting(), {'r': 'g', 'b': 'G', 'y': 'y'})),
            ('Deco/Bunting harvest', recolour(bunting(), {'b': 'o2', 'g': 'Y'})),
            ('Deco/Bunting christmas', recolour(bunting(), {'y': 'c', 'b': 'G2', 'g': 'G2'}))]
VER = sys.argv[3] if len(sys.argv) > 3 else 'v4'

if __name__ == '__main__':
    v3 = Image.open(SRC).convert('RGBA'); y0 = v3.height; h = max(len(g) for _, g in ART)
    sheet = Image.new('RGBA', (v3.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v3, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': len(g[0]), 'h': len(g)}; x0 += len(g[0])
    sheet.save(f'{OUT}/our-art-{VER}.png'); json.dump(rects, open(f'{OUT}/festival-{VER}.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (200, 170, 120, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{OUT}/festival-preview.png')
