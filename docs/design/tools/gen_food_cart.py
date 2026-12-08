# Draws the festival food cart (CTL-890: the cart on the plaza, plain and Christmas), the four snacks (CTL-889: halo-halo,
# bibingka, pork barbecue, puto bumbong) and the Refreshed boost icon, in gen_food.py's style (pack palette, dark outline,
# 1x pixels) and appends them to the our-art sheet as a new row under v24 (v25).
# Usage: python3 -I gen_food_cart.py <our-art-v24.png> <our-art-v24.json> <out-dir>
#   writes <out-dir>/our-art-v25.png and <out-dir>/our-art-v25.json (earlier rects unchanged, a note line added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v24 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (242, 242, 236), 'W': (210, 210, 200), 'n': (176, 120, 72), 'N': (122, 74, 42),
     'd': (92, 52, 34), 'k': (230, 150, 70), 'g': (110, 160, 80), 'G': (70, 120, 60), 'p': (240, 170, 190),
     'e': (210, 120, 90), 'r': (200, 60, 55), 'R': (150, 40, 45), 'c': (246, 232, 196), 'y': (240, 205, 90),
     'u': (150, 100, 190), 'U': (110, 70, 150), 'b': (150, 200, 235), 'm': (150, 80, 50), 'M': (110, 55, 40),
     't': (80, 200, 190), 'T': (40, 140, 140), 'l': (225, 225, 220), 's': (120, 120, 120)}

def fix(rows, n=16):
    rows = [r.ljust(n, '.')[:n] for r in rows]
    rows += ['.' * n] * (n - len(rows))
    assert len(rows) == n
    return rows

HALO = fix([  # tall glass of shaved ice with purple ube, bits and a spoon
    "", "..........o", "...ooooo.o", "..owwwwwoo", ".owuuUuwwwo", ".owwyrwgwwo", ".obwwwwwwbo", "..obpwUwbo",
    "..obbwbbbo", "...obbbbo", "...obbbbo", "....obbo", "....obbo", "...oooooo", "...owwwwo", "...oooooo"])

BIBINGKA = fix([  # round golden rice cake with a coconut top, on a banana leaf
    "", "", "", "....oooooooo", "..ooykkkkkkyoo", ".oykwwkkwwkkkyo", ".okkkkkkkkkkkko", ".oNkkkrkkkkrkNo",
    ".ogNkkkkkkkkNgo", "oGggoNNNNNNoggGo", "oGgGggggggggGgGo", ".ooGGGGGGGGGGoo", "...oooooooooo"])

BARBECUE = fix([  # two skewers of glazed pork cubes, stick ends to the right
    "", "", "..oooo", ".ommmmo", ".omRmMo.ooooo", ".ommmmmosssss", "..oooooo", "",
    "..oooo", ".ommmmo", ".omMmRo.ooooo", ".ommmmmosssss", "..oooooo"])

PUTO = fix([  # purple rice-cake logs on a banana leaf with grated coconut
    "", "", "", "", "...ooooooooo", "..ouuuUuuuuuo", ".ouUuuuuuUuuo", ".ouuuuuuwwuuo", "..ooooooooooo",
    "..oggggggggggo", ".oGgwwgwgwwgGo", "oGggwgwwgwgggGo", "oGGGGGGGGGGGGGo", ".oooooooooooo"])

ICON = fix([  # a teal leaf with a little up arrow (Refreshed: stamina costs 10% less)
    "...tt", "..tTTt", ".tTttTt", ".tTtTTt", ".tTTTTt", "..tTTt", "...tt", ""], 8)

def cart(christmas):
    im = [[None] * 32 for _ in range(32)]
    def px(x, y, k):
        if 0 <= x < 32 and 0 <= y < 32: im[y][x] = k
    def rect(x0, y0, x1, y1, k):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1): px(x, y, k)
    def disc(cx, cy, r, k):
        for y in range(cy - r, cy + r + 1):
            for x in range(cx - r, cx + r + 1):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r + r // 2: px(x, y, k)
    # awning: slanted striped roof y 3..9 with a scalloped edge
    rect(3, 3, 28, 4, 'o')
    for y in (5, 6, 7, 8):
        for x in range(2, 30):
            px(x, y, 'r' if (x // 3) % 2 == 0 else 'c')
        px(2, y, 'o'); px(29, y, 'o')
    for x in range(2, 30):
        px(x, 9, 'o')
    for x in range(2, 30, 3):  # scallops
        px(x + 1, 10, 'o'); px(x + 2, 10, 'o')
        px(x, 9, 'o')
    for x in range(3, 29):
        if (x - 2) % 3 != 0: px(x, 9, 'R' if (x // 3) % 2 == 0 else 'W')
    # posts
    rect(4, 10, 4, 17, 'o'); rect(27, 10, 27, 17, 'o'); rect(5, 10, 5, 17, 'N'); rect(26, 10, 26, 17, 'N')
    # counter top and food on it
    rect(3, 17, 28, 17, 'o'); rect(3, 18, 28, 18, 'k')
    # body
    rect(3, 19, 28, 26, 'n')
    for x in range(3, 29): px(x, 19, 'N'); px(x, 26, 'N')
    for x in (3, 28):
        rect(x, 19, x, 26, 'o')
    rect(3, 27, 28, 27, 'o')
    for x in range(8, 29, 6): rect(x, 20, x, 25, 'N')   # planks
    rect(10, 21, 21, 24, 'N'); rect(11, 22, 20, 23, 'k')  # a menu board
    px(13, 22, 'o'); px(15, 22, 'o'); px(17, 22, 'o'); px(14, 23, 'o'); px(16, 23, 'o')
    # food on the counter (inside the opening y 11..16): a bowl, skewers, a cake
    rect(8, 14, 11, 16, 'w'); rect(8, 16, 11, 16, 'u'); px(9, 14, 'p'); px(10, 14, 'y'); px(10, 13, 'o')
    rect(15, 13, 15, 16, 's'); rect(17, 13, 17, 16, 's'); rect(14, 14, 14, 15, 'm'); rect(16, 14, 16, 15, 'm')
    rect(18, 14, 18, 15, 'm')
    rect(21, 15, 24, 16, 'y'); rect(22, 14, 23, 14, 'k')
    # wheels
    for cx in (9, 22):
        disc(cx, 27, 4, 'o'); disc(cx, 27, 3, 'N'); disc(cx, 27, 1, 'k')
        px(cx, 24, 'n'); px(cx, 30, 'n')
    rect(2, 29, 29, 29, None)
    # tow handle
    px(1, 23, 'o'); px(0, 24, 'o'); px(1, 24, 'o')
    rect(0, 25, 2, 25, 'N')
    if christmas:
        # red bow on the awning and a small star hanging at the right post
        for x, y in ((14, 2), (15, 2), (16, 2), (17, 2)): px(x, y, 'R')
        rect(13, 0, 14, 2, 'r'); rect(17, 0, 18, 2, 'r')
        px(13, 0, 'o'); px(18, 0, 'o'); px(12, 1, 'o'); px(19, 1, 'o')
        rect(15, 1, 16, 3, 'r'); px(15, 2, 'R'); px(16, 2, 'R')
        px(15, 0, 'o'); px(16, 0, 'o')
        for x, y in ((24, 11), (23, 12), (24, 12), (25, 12), (24, 13)): px(x, y, 'y')
        px(24, 10, 'o')
    # outline pass: any opaque pixel touching empty space that isn't already outline gets no change (shape is drawn dark)
    return [''.join(k or '.' for k in row) for row in im]

CART = cart(False)
CART_XMAS = cart(True)

SPRITES = [('Prop/Food cart', CART, 32), ('Prop/Food cart christmas', CART_XMAS, 32),
           ('Snack/Halo-halo', HALO, 16), ('Snack/Bibingka', BIBINGKA, 16), ('Snack/Pork barbecue', BARBECUE, 16),
           ('Snack/Puto bumbong', PUTO, 16), ('Icon/Refreshed', ICON, 8)]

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
    data['note'] = old['note'] + (f' v{new} adds the CTL-890 food cart (Prop/Food cart, Prop/Food cart christmas), the CTL-889 '
                                  f'snacks (Snack/Halo-halo, Bibingka, Pork barbecue, Puto bumbong) and the Refreshed icon '
                                  f'(Icon/Refreshed), drawn by docs/design/tools/gen_food_cart.py in a row under v{v} at y '
                                  f'{y0}; earlier rects are unchanged.')
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
