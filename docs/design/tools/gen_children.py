# Draws the CTL-917 children for the village and the house: Family/Child (16 x 24) and Family/Teen (16 x 28), each in two
# palettes (Family/Child 2, Family/Teen 2): standing still, facing the front, feet on the bottom row, in the pack palette
# (dark outline 59,42,38 like the Pet bed / Crib art). They go on the our-art sheet in a row under v28 at y 1275.
# Usage: python3 -I gen_children.py <our-art-v28.png> <our-art-v28.json> <out-dir>
#   writes <out-dir>/our-art-v29.png and <out-dir>/our-art-v29.json (earlier rects unchanged, a note sentence added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v28 art).
import json, sys
from PIL import Image

OUT = (59, 42, 38)
# palette 1: brown hair, green shirt, blue trousers; palette 2: blond hair, red shirt, purple trousers, lighter skin
P1 = {'h': (110, 70, 42), 'H': (82, 52, 32), 's': (240, 196, 160), 'b': (232, 140, 150), 't': (110, 170, 110),
      'T': (78, 130, 84), 'p': (110, 150, 210), 'q': (80, 112, 170), 'k': (150, 100, 60)}
P2 = {'h': (232, 190, 90), 'H': (196, 150, 60), 's': (250, 214, 182), 'b': (238, 150, 160), 't': (226, 120, 90),
      'T': (184, 86, 66), 'p': (150, 120, 180), 'q': (110, 88, 140), 'k': (110, 70, 42)}


def figure(h, pal, teen):
    """h rows, 16 wide. Drawn from rows of (x0, x1, colour key) spans; outline added around everything."""
    img = {}  # (x, y) -> key

    def box(x0, y0, x1, y1, k):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                img[(x, y)] = k
    cx = 4  # head spans x 4..11
    # head: 1..9 (outline added later), hair on top, skin face
    box(4, 1, 11, 9, 's')
    box(4, 1, 11, 3, 'h')
    box(4, 4, 5, 4, 'h'); box(10, 4, 11, 4, 'h')            # fringe corners
    box(5, 2, 5, 2, 'H'); box(9, 2, 9, 2, 'H')
    if teen:
        box(4, 4, 4, 8, 'h'); box(11, 4, 11, 8, 'h')       # hair to the jaw on both sides
        box(4, 3, 7, 4, 'h'); box(8, 4, 8, 4, 'h')          # side parting
        box(4, 2, 4, 2, 'H')
    img[(6, 6)] = 'E'; img[(9, 6)] = 'E'                     # eyes
    img[(5, 7)] = 'b'; img[(10, 7)] = 'b'                    # blush
    if teen:
        img[(7, 8)] = 'b'; img[(8, 8)] = 'b'                 # a small smile
    neck = 10
    body_top = neck
    body_h = 7 if not teen else 9
    # torso and sleeves
    box(5, body_top, 10, body_top + body_h - 1, 't')
    box(5, body_top + 1, 10, body_top + 1, 'T') if teen else None  # collar line
    box(5, body_top, 6, body_top, 'T'); box(9, body_top, 10, body_top, 'T')  # collar
    box(3, body_top + 1, 4, body_top + body_h - 2, 't'); box(11, body_top + 1, 12, body_top + body_h - 2, 't')
    box(3, body_top + body_h - 1, 4, body_top + body_h - 1, 's'); box(11, body_top + body_h - 1, 12, body_top + body_h - 1, 's')
    y = body_top + body_h
    # trousers (2 rows, a belt line in the dark tone), then two legs
    box(5, y, 10, y + 1, 'p'); box(5, y, 10, y, 'q')
    y += 2
    leg = 2 if not teen else 4
    box(5, y, 7, y + leg - 1, 'p'); box(8, y, 10, y + leg - 1, 'p')
    y += leg
    box(4, y, 7, y + 1, 'k'); box(8, y, 11, y + 1, 'k')   # shoes
    assert y + 2 <= h - 1 + 1, (y, h)
    # outline: every empty neighbour (4-way) of a filled pixel, except the gap between the legs
    out = set()
    for (x, yy) in list(img):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            n = (x + dx, yy + dy)
            if n not in img:
                out.add(n)
    sp = Image.new('RGBA', (16, h), (0, 0, 0, 0))
    for (x, yy) in out:
        if 0 <= x < 16 and 0 <= yy < h:
            sp.putpixel((x, yy), OUT + (255,))
    for (x, yy), k in img.items():
        sp.putpixel((x, yy), (OUT if k == 'E' else pal[k]) + (255,))
    # feet must sit on the bottom row
    assert sp.getpixel((5, h - 1))[3] == 255 or sp.getpixel((6, h - 1))[3] == 255
    return sp


SPRITES = [('Family/Child', 24, P1, False), ('Family/Child 2', 24, P2, False),
           ('Family/Teen', 28, P1, True), ('Family/Teen 2', 28, P2, True)]

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA'); y0 = base.height
    sheet = Image.new('RGBA', (base.width, y0 + 28), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    new = v + 1
    data = dict(old); data['sprites'] = dict(old['sprites'])
    x = 0
    for name, h, pal, teen in SPRITES:
        sheet.alpha_composite(figure(h, pal, teen), (x, y0))
        data['sprites'][name] = {'x': x, 'y': y0, 'w': 16, 'h': h}
        x += 17
    sheet.save(f'{out}/our-art-v{new}.png')
    data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['note'] = old['note'] + (f' v{new} adds the CTL-917 children (Family/Child and Family/Child 2, 16 x 24; Family/Teen '
                                  f'and Family/Teen 2, 16 x 28: standing figures in two palettes; drawn by '
                                  f'docs/design/tools/gen_children.py) in a row under v{v} at y {y0}; earlier rects are unchanged.')
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
