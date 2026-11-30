# Draws the D-1604 art the packs don't have and appends it to the our-art sheet under v18 as v19:
#   - the Town-level buildings are all pack art (public school = Cozy Town school, rural bank = library, restaurant =
#     pub, repair shop = blacksmith, health center = bakery, barber shop = arcade); for the last two only a sign is ours:
#     a plain board with the name in Micro 5 (the UI's pixel font), drawn over the building's own sign. SIGNS gives each
#     board's building (the door GIF, frame 0) and where its top-left goes in that frame.
#   - the regional fair trophy (16 x 24), the founder's statue (32 x 56), a legacy plaque on its stand (24 x 24)
#   - 16 x 16 icons for the town board and its sheets: the six buildings, the statue, the trophy, the plaque
#   - the D-1202 hats (straw hat, fishing hat, miner helmet) as layer sheets on the Cozy People body's frame grid: the
#     walk block, 8 frames x 4 rows (down, up, right, left) of 32 x 32 = 256 x 128, the same cells as the pack's hat
#     layers, so a hat is stacked on a character cell by cell like hair (D-1301: hats sit on the head, not on a fixed
#     spot). The head bobs 0, -1, -2, 0 px over each 4 walk frames (measured on the pack's hat_cowboy); each hat has a
#     front, a back and a side view, the left row is the side view mirrored, and the brim sits about 5 px into the head.
# Our own art in the pack palette with the pack's dark outline (the fill-then-trace method of gen_vehicles.py).
# Usage: python3 -I gen_town.py <our-art-v18.png> <out-dir>
#   writes <out-dir>/our-art-v19.png, town-v19.json (the new rects) and town-preview.png (3x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v18 art).
import json, os, sys
from PIL import Image, ImageDraw, ImageFont

C = {'o': (59, 42, 38), 'w': (255, 248, 235), 'W': (220, 210, 190), 'r': (200, 72, 60), 'R': (150, 48, 44),
     'b': (176, 120, 72), 'B': (122, 80, 46), 'y': (242, 193, 78), 'Y': (196, 140, 50), 'q': (160, 210, 230),
     'Q': (110, 160, 200), 'k': (70, 64, 72), 'K': (140, 134, 140), 'm': (206, 206, 214), 'M': (150, 150, 164),
     'v': (80, 120, 190), 'V': (56, 84, 146), 'e': (150, 170, 110), 'E': (110, 128, 80), 'n': (40, 30, 30),
     'l': (214, 170, 110), 'g': (134, 186, 92), 's': (226, 206, 150), 'S': (196, 170, 112)}


class Layer:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[None] * w for _ in range(h)]

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = c

    def rect(self, x, y, w, h, c):
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                self.set(xx, yy, c)

    def line(self, x0, y0, x1, y1, c):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1):
            self.set(round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n), c)

    def disc(self, cx, cy, rx, ry, c):
        for yy in range(cy - ry, cy + ry + 1):
            for xx in range(cx - rx, cx + rx + 1):
                if ((xx - cx) / max(rx, 0.5)) ** 2 + ((yy - cy) / max(ry, 0.5)) ** 2 <= 1.05:
                    self.set(xx, yy, c)

    def tri(self, cx, top, half, h, c):
        for i in range(h):
            w = round(half * i / max(h - 1, 1))
            self.rect(cx - w, top + i, 2 * w + 1, 1, c)

    def outlined(self):
        out = Layer(self.w, self.h)
        for y in range(self.h):
            out.px[y] = list(self.px[y])
        for y in range(self.h):
            for x in range(self.w):
                if self.px[y][x] is None and any(
                        0 <= x + dx < self.w and 0 <= y + dy < self.h and self.px[y + dy][x + dx] not in (None, 'o')
                        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    out.px[y][x] = 'o'
        return out

    def image(self):
        im = Image.new('RGBA', (self.w, self.h), (0, 0, 0, 0))
        for y in range(self.h):
            for x in range(self.w):
                if self.px[y][x]:
                    im.putpixel((x, y), C[self.px[y][x]] + (255,))
        return im


# --- signs over pack buildings ---
FONT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'fonts', 'micro5', 'Micro5-Regular.ttf')


def text(L, x, y, s, c):
    """Micro 5 at 10 px (5 px capitals), hard-edged: no anti-aliasing in pixel art."""
    font = ImageFont.truetype(FONT, 10)
    im = Image.new('L', (L.w, L.h), 0)
    ImageDraw.Draw(im).text((x, y - 3), s, font=font, fill=255)
    for yy in range(L.h):
        for xx in range(L.w):
            if im.getpixel((xx, yy)) > 128:
                L.set(xx, yy, c)


def sign_health_center():  # over the bakery's bread medallion, in the gable
    L = Layer(34, 15)
    L.rect(0, 0, 34, 15, 'w'); L.rect(0, 13, 34, 2, 'W')
    L.rect(4, 4, 2, 6, 'r'); L.rect(2, 6, 6, 2, 'r')
    text(L, 11, 2, 'HEALTH', 'r'); text(L, 11, 8, 'CENTER', 'r')
    return L.outlined()


def sign_barber_shop():  # over the arcade's panel
    L = Layer(54, 19)
    L.rect(0, 0, 54, 19, 'w'); L.rect(0, 17, 54, 2, 'W')
    text(L, 8, 4, 'BARBER SHOP', 'n')
    for x in range(4, 50):
        L.set(x, 12, ('r', 'w', 'v')[(x // 2) % 3]); L.set(x, 13, ('r', 'w', 'v')[((x + 1) // 2) % 3])
    return L.outlined()


# the board's top-left in the building's door GIF frame 0 (the outline adds 1 px round the board)
SIGNS = {'Sign/Health center': {'building': 'town buildings_gifs/bakery_door.gif', 'at': [29, 41]},
         'Sign/Barber shop': {'building': 'town buildings_gifs/arcade_door.gif', 'at': [19, 52]}}


def trophy():
    L = Layer(16, 24)
    L.rect(4, 2, 8, 9, 'y'); L.disc(8, 10, 4, 3, 'y'); L.rect(4, 2, 8, 1, 'w'); L.rect(10, 3, 1, 7, 'Y')
    L.rect(1, 4, 3, 1, 'y'); L.rect(1, 4, 1, 4, 'y'); L.rect(1, 8, 3, 1, 'y')
    L.rect(12, 4, 3, 1, 'y'); L.rect(14, 4, 1, 4, 'y'); L.rect(12, 8, 3, 1, 'y')
    L.rect(7, 13, 2, 3, 'Y'); L.rect(5, 16, 6, 1, 'y')
    L.rect(3, 17, 10, 5, 'B'); L.rect(5, 18, 6, 2, 'W'); L.rect(3, 21, 10, 1, 'n')
    return L.outlined()


def statue():
    L = Layer(32, 56)
    # the plinth: stone blocks and a bronze plaque
    L.rect(4, 38, 24, 16, 'K'); L.rect(4, 52, 24, 2, 'M'); L.rect(2, 54, 28, 2, 'M'); L.rect(6, 36, 20, 2, 'M')
    L.rect(4, 45, 24, 1, 'M'); L.rect(11, 41, 10, 7, 'Y'); L.rect(12, 42, 8, 1, 'B'); L.rect(12, 44, 8, 1, 'B')
    # the founder in grey stone: hat, head, coat, one arm raised toward the village
    s, d = 'm', 'M'
    L.rect(12, 18, 9, 18, s); L.rect(12, 32, 9, 4, d); L.rect(15, 20, 1, 12, d)          # coat
    L.rect(13, 34, 3, 2, d); L.rect(17, 34, 3, 2, d)                                      # feet
    L.disc(16, 13, 4, 4, s); L.rect(14, 15, 4, 1, d)                                     # head
    L.rect(11, 9, 11, 2, d); L.rect(13, 5, 7, 4, s)                                      # hat
    L.rect(9, 19, 3, 9, s); L.line(21, 19, 25, 11, s); L.line(22, 19, 26, 11, s); L.rect(25, 8, 2, 3, s)   # arms
    return L.outlined()


def legacy_plaque():
    L = Layer(24, 24)
    L.rect(4, 18, 16, 5, 'K'); L.rect(4, 22, 16, 1, 'M'); L.rect(10, 12, 4, 6, 'M')
    L.rect(2, 2, 20, 12, 'Y'); L.rect(3, 3, 18, 10, 'y'); L.rect(5, 5, 14, 1, 'B'); L.rect(5, 8, 10, 1, 'B')
    L.rect(5, 10, 12, 1, 'B'); L.rect(3, 3, 18, 1, 'w')
    return L.outlined()


# --- icons (16 x 16) ---
def icon(kind):
    L = Layer(16, 16)
    if kind == 'school':
        L.rect(2, 7, 12, 7, 'w'); L.tri(8, 2, 7, 6, 'r'); L.rect(7, 9, 3, 5, 'B'); L.rect(3, 9, 3, 2, 'q')
        L.rect(11, 9, 2, 2, 'q'); L.rect(7, 4, 2, 2, 'y')
    elif kind == 'health':
        L.rect(2, 3, 12, 10, 'w'); L.rect(7, 4, 2, 8, 'r'); L.rect(4, 7, 8, 2, 'r')
    elif kind == 'bank':
        L.tri(8, 1, 7, 4, 'K'); L.rect(2, 5, 12, 1, 'M'); L.rect(2, 13, 12, 2, 'M')
        for x in (3, 6, 9, 12):
            L.rect(x, 6, 2, 7, 'm')
    elif kind == 'restaurant':
        L.disc(8, 10, 6, 3, 'w'); L.disc(8, 9, 4, 2, 'y'); L.rect(2, 10, 12, 1, 'W')
        L.line(5, 6, 6, 3, 'm'); L.line(8, 6, 8, 2, 'm'); L.line(11, 6, 10, 3, 'm')
    elif kind == 'repair':
        L.line(3, 13, 10, 6, 'K'); L.line(4, 13, 11, 6, 'K'); L.disc(11, 5, 3, 3, 'K'); L.rect(11, 3, 2, 2, None)
        L.set(12, 4, None); L.set(11, 4, None)
    elif kind == 'barber':
        L.rect(6, 3, 4, 10, 'w')
        for i in range(0, 10, 3):
            L.line(6, 3 + i, 9, 1 + i, 'r' if (i // 3) % 2 == 0 else 'v')
        L.disc(8, 2, 2, 1, 'm'); L.rect(5, 13, 6, 2, 'M')
    elif kind == 'statue':
        L.rect(4, 11, 8, 4, 'K'); L.rect(6, 5, 4, 6, 'm'); L.disc(8, 4, 2, 2, 'm'); L.line(10, 6, 12, 2, 'm')
    elif kind == 'trophy':
        L.rect(5, 2, 6, 6, 'y'); L.disc(8, 7, 3, 2, 'y'); L.rect(2, 3, 3, 1, 'y'); L.rect(2, 3, 1, 3, 'y')
        L.rect(11, 3, 3, 1, 'y'); L.rect(13, 3, 1, 3, 'y'); L.rect(7, 9, 2, 2, 'Y'); L.rect(4, 11, 8, 3, 'B')
    elif kind == 'plaque':
        L.rect(2, 3, 12, 8, 'y'); L.rect(4, 5, 8, 1, 'B'); L.rect(4, 7, 6, 1, 'B'); L.rect(7, 11, 2, 2, 'M')
        L.rect(4, 13, 8, 2, 'K')
    return L.outlined()


# --- hats on the frame grid ---
def hat_view(kind, view):
    """A hat in a 16 x 12 box; the box's top-left goes to (8, 10 + bob) in a 32 x 32 body cell."""
    L = Layer(16, 12)
    if kind == 'straw':
        cx = 8 if view != 'side' else 7
        L.rect(cx - 4, 1, 8, 5, 'y'); L.rect(cx - 4, 1, 8, 1, 'w'); L.rect(cx - 4, 5, 8, 1, 'r')
        L.rect(0, 6, 16, 2, 'y'); L.rect(1, 8, 14, 1, 'Y')
        if view == 'down':
            L.rect(2, 7, 12, 1, 'Y')
    elif kind == 'fishing':
        cx = 8 if view != 'side' else 7
        L.disc(cx, 4, 5, 3, 'e'); L.rect(cx - 5, 4, 10, 3, 'e'); L.rect(cx - 5, 6, 10, 1, 'E')
        L.line(1, 9, 3, 7, 'e'); L.line(14, 9, 12, 7, 'e'); L.rect(3, 7, 10, 2, 'e'); L.rect(1, 9, 14, 1, 'E')
        if view == 'side':
            L.rect(cx + 3, 3, 2, 2, 'y')                                    # a lure pinned on the side
    elif kind == 'miner':
        L.disc(8, 5, 6, 4, 'y'); L.rect(2, 5, 12, 3, 'y'); L.rect(2, 5, 12, 1, 'w'); L.rect(7, 1, 2, 6, 'Y')
        L.rect(1, 8, 14, 1, 'Y')
        if view == 'down':
            L.rect(6, 4, 4, 3, 'k'); L.rect(7, 5, 2, 1, 'w')               # the lamp, front
        elif view == 'side':
            L.rect(12, 4, 3, 3, 'k'); L.rect(14, 5, 1, 1, 'w')             # the lamp, at the front edge
    return L.outlined()


BOB = [0, -1, -2, 0, 0, -1, -2, 0]


def hat_sheet(kind):
    sheet = Image.new('RGBA', (256, 128), (0, 0, 0, 0))
    views = {'down': hat_view(kind, 'down').image(), 'up': hat_view(kind, 'up').image(),
             'right': hat_view(kind, 'side').image()}
    views['left'] = views['right'].transpose(Image.FLIP_LEFT_RIGHT)
    for row, d in enumerate(('down', 'up', 'right', 'left')):
        for col in range(8):
            sheet.alpha_composite(views[d], (col * 32 + 8, row * 32 + 10 + BOB[col]))
    return sheet


def main(src, out):
    prev = Image.open(src).convert('RGBA'); y0 = prev.height
    items = [('Sign/Health center', sign_health_center().image()), ('Sign/Barber shop', sign_barber_shop().image()),
             ('Prop/Trophy', trophy().image()), ('Prop/Founder statue', statue().image()),
             ('Prop/Legacy plaque', legacy_plaque().image())]
    items += [(f'Icon/{n.title()}', icon(n).image())
              for n in ('school', 'health', 'bank', 'restaurant', 'repair', 'barber', 'statue', 'trophy', 'plaque')]
    items += [(f'Hat layer/{n}', hat_sheet(k)) for n, k in
              (('Straw hat', 'straw'), ('Fishing hat', 'fishing'), ('Miner helmet', 'miner'))]
    width = prev.width; x = 0; y = y0; row_h = 0; rects = {}; placed = []
    for name, im in items:
        if x + im.width > width:
            x = 0; y += row_h + 1; row_h = 0
        placed.append((im, x, y)); rects[name] = {'x': x, 'y': y, 'w': im.width, 'h': im.height}
        x += im.width + 1; row_h = max(row_h, im.height)
    sheet = Image.new('RGBA', (width, y + row_h), (0, 0, 0, 0)); sheet.alpha_composite(prev, (0, 0))
    for im, px, py in placed:
        sheet.alpha_composite(im, (px, py))
    sheet.save(f'{out}/our-art-v19.png'); json.dump({'sprites': rects, 'signs': SIGNS}, open(f'{out}/town-v19.json', 'w'), indent=1)
    pv = sheet.crop((0, y0, width, y + row_h)); bg = Image.new('RGBA', pv.size, (201, 180, 138, 255)); bg.alpha_composite(pv)
    bg.resize((pv.width * 3, pv.height * 3), Image.NEAREST).save(f'{out}/town-preview.png')


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
