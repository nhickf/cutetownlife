# Draws the CTL-892 fix request art: Prop/Broken fence and Prop/Broken roof (16 x 16 decals shown at a fix spot while a
# fix request is open there) and FX/Hammer (3 frames of 16 x 16, 80 ms, played on the spot when a fix is done), in the
# food-cart style (pack palette, dark outline, 1x pixels), as a new row under the last row of the sheet (v26).
# Usage: python3 -I gen_fix.py <our-art-v25.png> <our-art-v25.json> <out-dir>
#   writes <out-dir>/our-art-v26.png and <out-dir>/our-art-v26.json (earlier rects unchanged, a note sentence added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v25 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (242, 242, 236), 'W': (210, 210, 200), 'n': (176, 120, 72), 'N': (122, 74, 42),
     'd': (92, 52, 34), 'k': (230, 150, 70), 'r': (200, 60, 55), 'R': (150, 40, 45), 'c': (246, 232, 196),
     'y': (240, 205, 90), 'm': (150, 80, 50), 'M': (110, 55, 40), 's': (120, 120, 120), 'l': (225, 225, 220)}

class Img:
    def __init__(self): self.g = [['.'] * 16 for _ in range(16)]
    def px(self, x, y, k):
        if 0 <= x < 16 and 0 <= y < 16: self.g[y][x] = k
    def rect(self, x0, y0, x1, y1, k):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1): self.px(x, y, k)
    def box(self, x0, y0, x1, y1, fill, edge='o'):
        self.rect(x0, y0, x1, y1, edge); self.rect(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill)
    def rows(self): return [''.join(r) for r in self.g]

def fence():
    i = Img()
    # two posts
    for x0 in (1, 12):
        i.box(x0, 3, x0 + 2, 13, 'n'); i.rect(x0 + 1, 4, x0 + 1, 12, 'k'); i.px(x0 + 1, 3, 'N')
    # intact top rail on the left half, snapped and hanging on the right
    i.box(3, 5, 8, 7, 'n'); i.rect(4, 6, 7, 6, 'k')
    i.px(9, 6, 'o'); i.px(9, 7, 'N'); i.px(10, 7, 'o')        # the splintered end
    i.box(9, 8, 12, 10, 'n'); i.rect(10, 9, 11, 9, 'N')        # the lower rail hanging from the right post
    i.px(8, 8, 'o'); i.px(8, 9, 'o')
    i.rect(3, 11, 4, 11, 'o'); i.px(3, 10, 'o')
    # loose plank on the ground with a nail
    i.box(3, 13, 10, 15, 'k'); i.px(5, 14, 'o'); i.px(8, 14, 'N')
    i.px(2, 14, 'o'); i.px(2, 15, 'o')
    return i.rows()

def roof():
    i = Img()
    # roof tile patch, three rows of red tiles, with a hole and displaced tiles
    i.rect(0, 2, 15, 13, 'o')
    for y, off in ((3, 0), (6, 2), (9, 0)):
        for x in range(1, 15):
            k = 'r' if ((x + off) // 3) % 2 == 0 else 'R'
            for yy in (y, y + 1): i.px(x, yy, k)
        for x in range(1, 15):
            i.px(x, y + 2, 'o')
    # hole through the roof (dark with a sliver of sky/board)
    i.rect(5, 4, 10, 9, 'o'); i.rect(6, 5, 9, 8, 'd'); i.rect(7, 5, 8, 6, 'M'); i.px(6, 8, 'M')
    # cracked board across the hole
    i.rect(4, 7, 11, 8, 'n'); i.rect(4, 6, 11, 6, 'o'); i.rect(4, 9, 11, 9, 'o')
    i.px(7, 7, 'o'); i.px(8, 8, 'o'); i.px(7, 8, 'N')
    # displaced tiles: one slid down on the ground, one tilted
    i.box(11, 12, 15, 14, 'r'); i.px(13, 13, 'R')
    i.box(0, 13, 4, 15, 'R'); i.px(2, 14, 'r')
    return i.rows()

def hammer():
    fs = []
    # frame 1: hammer raised (head up-left, handle down-right)
    a = Img()
    a.box(2, 1, 8, 5, 's'); a.rect(3, 2, 7, 2, 'l'); a.rect(3, 4, 7, 4, 'W')
    a.rect(6, 6, 9, 6, 'o')
    for k in range(6): a.px(6 + k, 6 + k, 'o'); a.px(7 + k, 6 + k, 'n'); a.px(8 + k, 6 + k, 'o')
    a.px(12, 13, 'N')
    fs.append(a.rows())
    # frame 2: hammer striking, impact star at the bottom
    b = Img()
    b.box(3, 5, 9, 9, 's'); b.rect(4, 6, 8, 6, 'l'); b.rect(4, 8, 8, 8, 'W')
    b.rect(9, 7, 13, 7, 'o'); b.rect(9, 6, 13, 6, 'o'); b.rect(9, 8, 13, 8, 'o'); b.rect(9, 7, 13, 7, 'n')
    for x, y in ((3, 12), (4, 12), (5, 12), (2, 13), (3, 13), (4, 13), (5, 13), (6, 13), (3, 14), (4, 14), (5, 14)):
        b.px(x, y, 'y')
    b.px(4, 13, 'w'); b.px(4, 11, 'y'); b.px(1, 12, 'k'); b.px(7, 12, 'k'); b.px(1, 15, 'k'); b.px(7, 15, 'k')
    fs.append(b.rows())
    # frame 3: chips and sparkle flying, hammer lifted back
    c = Img()
    c.box(8, 1, 13, 4, 's'); c.rect(9, 2, 12, 2, 'l')
    c.rect(11, 5, 12, 6, 'o'); c.px(12, 5, 'n'); c.px(12, 6, 'n')
    for x, y, k in ((2, 8, 'k'), (3, 8, 'n'), (2, 9, 'N'), (6, 5, 'k'), (6, 6, 'n'), (5, 11, 'k'), (6, 11, 'N'),
                    (9, 10, 'n'), (10, 10, 'k'), (10, 11, 'N'), (13, 9, 'k')):
        c.px(x, y, k)
    for x, y in ((4, 13), (3, 14), (4, 14), (5, 14), (4, 15), (8, 13)):
        c.px(x, y, 'y')
    c.px(4, 14, 'w')
    fs.append(c.rows())
    return [''.join(f[y] for f in fs) for y in range(16)]

SPRITES = [('Prop/Broken fence', fence(), 16), ('Prop/Broken roof', roof(), 16), ('FX/Hammer', hammer(), 48)]

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA')
    y0 = max(s['y'] + s['h'] for s in old['sprites'].values())
    sheet = Image.new('RGBA', (base.width, max(base.height, y0 + 16)), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    new = v + 1
    data = dict(old); data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['sprites'] = dict(old['sprites'])
    x = 0
    for name, rows, w in SPRITES:
        for y, row in enumerate(rows):
            assert len(row) == w
            for xx, c in enumerate(row):
                if c != '.': sheet.putpixel((x + xx, y0 + y), C[c] + (255,))
        e = {'x': x, 'y': y0, 'w': w, 'h': 16}
        if name == 'FX/Hammer':
            e.update(frames=3, frameMs=80, cue='Fix done: a hammer blow on the spot (CTL-892)')
        data['sprites'][name] = e
        x += w
    assert x <= base.width
    sheet.save(f'{out}/our-art-v{new}.png')
    data['note'] = old['note'] + (f' v{new} adds the CTL-892 fix request art (Prop/Broken fence, Prop/Broken roof: 16 x 16 decals '
                                  f'shown at a fix spot while a fix request is open there; FX/Hammer: the D-602 hammer effect, 3 '
                                  f'frames of 16 x 16, 80 ms, played on the spot when a fix is done; drawn by '
                                  f'docs/design/tools/gen_fix.py) in a row under v{v} at y {y0}; earlier rects are unchanged.')
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
