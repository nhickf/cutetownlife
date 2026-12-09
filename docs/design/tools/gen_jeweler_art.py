# Draws the CTL-929 traveling jeweler art in gen_pantry_art.py's / gen_food_cart.py's style (pack palette, dark outline,
# 1x pixels): Prop/Jeweler stand (32 x 32: a small wooden table with a purple cloth and a sign with a gem glyph) and
# Item/Ruby (16 x 16: a red cut gem, the red of Item/Fine ring). Appends them to the our-art sheet as a new row under
# v30 (v31), side by side from x 0.
# Usage: python3 -I gen_jeweler_art.py <our-art-v30.png> <our-art-v30.json> <out-dir>
#   writes <out-dir>/our-art-v31.png and <out-dir>/our-art-v31.json (earlier rects unchanged, a note sentence added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v30 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (242, 242, 236), 'W': (210, 210, 200), 'n': (176, 120, 72), 'N': (122, 74, 42),
     'k': (230, 150, 70), 'c': (246, 232, 196), 'y': (240, 205, 90), 'u': (150, 100, 190), 'U': (110, 70, 150),
     'v': (182, 140, 215), 'r': (200, 50, 62), 'R': (140, 30, 50), 'p': (244, 140, 150)}

RUBY = [  # a faceted, cut gem: table-cut top, pavilion below, a highlight top left
    "", "", "",
    "....oooooooo....",
    "...oppprrrrRo...",
    "..oprrrrrrrrRo..",
    ".oooooooooooooo.",
    ".orpprrrrrrrrRo.",
    "..orprrrrrrrRo..",
    "...orrrrrrrRo...",
    "....orrrrrRo....",
    ".....orrrRo.....",
    "......orRo......",
    ".......oo.......", "", ""]
RUBY = [r.ljust(16, '.')[:16] for r in RUBY]
assert len(RUBY) == 16

def stand():
    im = [[None] * 32 for _ in range(32)]
    def px(x, y, k):
        if 0 <= x < 32 and 0 <= y < 32: im[y][x] = k
    def rect(x0, y0, x1, y1, k):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1): px(x, y, k)
    def box(x0, y0, x1, y1, fill):  # outlined filled rectangle
        rect(x0, y0, x1, y1, 'o'); rect(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill)
    # sign: a little board on a post at the left, with a gem glyph
    rect(6, 14, 7, 20, 'o'); px(6, 14, 'N'); rect(6, 15, 6, 19, 'N')
    box(2, 2, 13, 12, 'c')
    rect(3, 3, 12, 3, 'W')
    # gem glyph: a small red diamond
    for (x, y, k) in ((6, 5, 'r'), (7, 5, 'r'), (5, 6, 'p'), (6, 6, 'r'), (7, 6, 'r'), (8, 6, 'R'),
                      (6, 7, 'r'), (7, 7, 'R'), (4, 6, 'o'), (9, 6, 'o'), (5, 5, 'o'), (8, 5, 'o'),
                      (5, 7, 'o'), (8, 7, 'o'), (6, 8, 'o'), (7, 8, 'o')):
        px(x, y, k)
    rect(4, 10, 11, 10, 'N')  # a line of writing
    # table top (wood) and legs
    rect(9, 14, 29, 14, 'o'); rect(9, 15, 29, 15, 'k')
    px(8, 15, 'o'); px(30, 15, 'o')
    rect(10, 28, 11, 30, 'o'); rect(26, 28, 27, 30, 'o'); px(10, 29, 'N'); px(26, 29, 'N')
    # cloth draped over the front, scalloped hem
    rect(9, 16, 30, 16, 'o')
    for y in range(17, 26):
        px(9, y, 'o'); px(30, y, 'o')
        for x in range(10, 30):
            px(x, y, 'u' if (x // 4) % 2 == 0 else 'U')
    for x in range(10, 30, 5): rect(x, 17, x, 24, 'v')  # folds
    for x in range(9, 31):
        k = 'o' if (x // 2) % 2 == 0 else 'U'
        px(x, 26, k)
    for x in range(9, 31, 2): px(x, 27, 'o')
    # gold trim along the hem
    rect(10, 25, 29, 25, 'y')
    # cloth on the tabletop: a purple runner with a few gems and glints
    rect(13, 12, 26, 13, 'u'); rect(13, 12, 26, 12, 'v')
    px(12, 13, 'o'); px(27, 13, 'o'); rect(13, 11, 26, 11, 'o'); px(12, 12, 'o'); px(27, 12, 'o')
    px(15, 12, 'r'); px(16, 12, 'p'); px(20, 12, 'y'); px(21, 12, 'y'); px(24, 12, 'W'); px(25, 12, 'w')
    px(16, 11, 'o'); px(21, 11, 'o')
    # glints
    for x, y in ((18, 8), (23, 6), (14, 9)):
        px(x, y, 'w'); px(x - 1, y, 'W'); px(x + 1, y, 'W'); px(x, y - 1, 'W'); px(x, y + 1, 'W')
    return [''.join(k or '.' for k in row) for row in im]

SPRITES = [('Prop/Jeweler stand', stand(), 32), ('Item/Ruby', RUBY, 16)]

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA'); y0 = base.height
    sheet = Image.new('RGBA', (base.width, y0 + 32), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    new = v + 1
    data = dict(old); data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['sprites'] = dict(old['sprites'])
    x = 0
    for name, rows, n in SPRITES:
        for y, row in enumerate(rows):
            for xx, c in enumerate(row):
                if c != '.': sheet.putpixel((x + xx, y0 + y), C[c] + (255,))
        data['sprites'][name] = {'x': x, 'y': y0, 'w': n, 'h': n}
        x += n
    assert x <= base.width
    sheet.save(f'{out}/our-art-v{new}.png')
    data['note'] = old['note'] + (f' v{new} adds the CTL-929 traveling jeweler (Prop/Jeweler stand, 32 x 32: a table with a '
                                  f'purple cloth and a small sign; Item/Ruby, 16 x 16: a red cut gem; drawn by '
                                  f'docs/design/tools/gen_jeweler_art.py) in a row under v{v} at y {y0}; earlier rects are '
                                  f'unchanged.')
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
