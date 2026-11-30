# Draws the D-1603 places the packs don't have and appends them to the our-art sheet under v17 as v18:
#   - the chapel (64 x 80): white walls, a red roof, a bell tower with a cross, an arched wooden door, two windows
#   - the region map (164 x 132), the Phone · Map "Region" view (D-1501): sea on the right, the village in the
#     middle, roads to the coast and pier, the quarry in the hills (top left), the city (top), the island offshore
#     (bottom right), rice fields round the village. Labels stay UI text, never in the art.
# Our own art in the pack palette with the pack's dark outline (the same fill-then-trace method as gen_vehicles.py).
# Usage: python3 -I gen_places.py <our-art-v17.png> <out-dir>
#   writes <out-dir>/our-art-v18.png, places-v18.json (the new rects) and places-preview.png (3x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v17 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (255, 248, 235), 'W': (220, 210, 190), 'r': (200, 72, 60), 'R': (150, 48, 44),
     'b': (176, 120, 72), 'B': (122, 80, 46), 'y': (242, 193, 78), 'Y': (196, 140, 50), 'q': (160, 210, 230),
     'Q': (110, 160, 200), 'k': (70, 64, 72), 'K': (140, 134, 140), 'm': (206, 206, 214), 'M': (150, 150, 164),
     'g': (134, 186, 92), 'G': (98, 150, 70), 'h': (78, 120, 58), 'e': (190, 214, 110), 's': (232, 206, 140),
     'S': (206, 176, 110), 'a': (94, 160, 206), 'A': (70, 128, 184), 'n': (40, 30, 30), 'l': (214, 170, 110)}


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

    def line(self, x0, y0, x1, y1, c, t=1):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1):
            x = round(x0 + (x1 - x0) * i / n); y = round(y0 + (y1 - y0) * i / n)
            self.rect(x - t // 2, y - t // 2, t, t, c)

    def disc(self, cx, cy, rx, ry, c):
        for yy in range(cy - ry, cy + ry + 1):
            for xx in range(cx - rx, cx + rx + 1):
                if ((xx - cx) / max(rx, 0.5)) ** 2 + ((yy - cy) / max(ry, 0.5)) ** 2 <= 1.05:
                    self.set(xx, yy, c)

    def tri(self, cx, top, half, h, c):  # a roof gable
        for i in range(h):
            w = round(half * i / max(h - 1, 1))
            self.rect(cx - w, top + i, 2 * w + 1, 1, c)

    def outlined(self, keep=()):
        out = Layer(self.w, self.h)
        for y in range(self.h):
            for x in range(self.w):
                out.px[y][x] = self.px[y][x]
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


def chapel():
    L = Layer(64, 80)
    # the hall: walls, roof (a gable seen at an angle), the base step
    L.rect(6, 44, 52, 30, 'w'); L.rect(6, 70, 52, 4, 'W'); L.rect(4, 74, 56, 4, 'K'); L.rect(4, 77, 56, 1, 'M')
    L.rect(3, 34, 58, 11, 'r'); L.rect(3, 43, 58, 2, 'R')
    for x in range(6, 60, 6):
        L.rect(x, 35, 1, 9, 'R')
    # the bell tower in the middle, over the door
    L.rect(24, 16, 16, 30, 'w'); L.rect(24, 42, 16, 2, 'W'); L.tri(32, 6, 10, 11, 'r'); L.rect(22, 16, 20, 2, 'R')
    L.rect(29, 22, 6, 8, 'n'); L.disc(32, 22, 3, 2, 'n'); L.disc(32, 27, 2, 2, 'y'); L.rect(31, 24, 2, 2, 'Y')
    L.rect(31, 0, 2, 7, 'Y'); L.rect(29, 2, 6, 2, 'Y')
    # the arched door and two windows
    L.rect(27, 54, 10, 20, 'B'); L.disc(32, 54, 5, 4, 'B'); L.rect(32, 52, 1, 22, 'b'); L.rect(28, 64, 1, 2, 'y')
    for x in (11, 45):
        L.rect(x, 50, 8, 12, 'Q'); L.disc(x + 4, 50, 4, 3, 'Q'); L.rect(x + 1, 52, 6, 9, 'q'); L.rect(x + 3, 47, 2, 15, 'W')
    return L.outlined()


def region_map():
    # 164 x 132: the size of the Map app's map area (D-1501), laid out under its labels (Quarry top left, City top
    # middle, Coast right, Village bottom left, Island bottom right)
    W, H = 164, 132
    L = Layer(W, H)
    L.rect(0, 0, W, H, 'g')
    # the sea on the right with a sandy shore, and the island offshore
    for y in range(H):
        sx = 128 + round(4 * ((y // 12) % 3 - 1)) - (y // 44) * 2
        L.rect(sx, y, W - sx, 1, 'a'); L.rect(sx - 3, y, 3, 1, 's')
    for y in range(0, H, 10):
        for x in range(134 + (y // 10 % 2) * 7, W, 14):
            L.rect(x, y + 3, 4, 1, 'A')
    L.disc(146, 108, 10, 7, 's'); L.disc(146, 107, 7, 5, 'G'); L.disc(143, 105, 3, 2, 'h'); L.disc(150, 108, 2, 2, 'h')
    # hills and the quarry (top left)
    L.disc(20, 12, 22, 14, 'G'); L.disc(40, 6, 12, 8, 'G'); L.disc(20, 12, 13, 8, 'K'); L.disc(19, 11, 7, 5, 'M')
    for x, y in ((13, 13), (22, 9), (26, 15)):
        L.rect(x, y, 3, 2, 'k')
    # the city at the top: grey blocks of buildings
    L.rect(66, 2, 46, 30, 'M')
    for (x, y, w, h) in ((69, 10, 9, 20), (80, 4, 8, 26), (90, 12, 10, 18), (102, 7, 8, 23)):
        L.rect(x, y, w, h, 'm'); L.rect(x, y, w, 2, 'K')
        for wy in range(y + 4, y + h - 2, 4):
            for wx in range(x + 2, x + w - 1, 3):
                L.rect(wx, wy, 1, 2, 'q')
    # rice fields round the village (striped paddies)
    for (x, y, w, h) in ((4, 46, 22, 16), (4, 66, 20, 20), (66, 96, 22, 18), (8, 104, 26, 16)):
        L.rect(x, y, w, h, 'e')
        for yy in range(y + 2, y + h, 3):
            L.rect(x + 1, yy, w - 2, 1, 'G')
    # roads (tan) from the village to the city, the quarry, the coast and pier
    L.line(48, 74, 84, 34, 's', 3); L.line(40, 72, 22, 22, 's', 3); L.line(56, 80, 124, 72, 's', 3)
    # the pier into the sea
    L.rect(124, 70, 20, 4, 'b'); L.rect(124, 73, 20, 1, 'B')
    for x in (128, 135, 142):
        L.rect(x, 74, 1, 3, 'B')
    # the village: a plaza and a cluster of roofs, the chapel's red roof and tower
    L.disc(46, 80, 15, 10, 'S'); L.disc(46, 80, 9, 6, 's')
    for (x, y, c) in ((34, 72, 'r'), (52, 70, 'Q'), (56, 82, 'r'), (32, 84, 'b'), (46, 88, 'Q'), (40, 77, 'b')):
        L.rect(x, y, 8, 4, c); L.rect(x, y + 4, 8, 3, 'w')
    L.rect(45, 73, 5, 5, 'w'); L.tri(47, 68, 3, 5, 'r')
    return L.outlined()


def main(src, out):
    prev = Image.open(src).convert('RGBA'); y0 = prev.height
    items = [('Place/Chapel', chapel().image()), ('Place/Region map', region_map().image())]
    width = prev.width; x = 0; rects = {}; h = max(im.height for _, im in items)
    sheet = Image.new('RGBA', (width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(prev, (0, 0))
    for name, im in items:
        sheet.alpha_composite(im, (x, y0)); rects[name] = {'x': x, 'y': y0, 'w': im.width, 'h': im.height}; x += im.width + 1
    sheet.save(f'{out}/our-art-v18.png'); json.dump(rects, open(f'{out}/places-v18.json', 'w'), indent=1)
    pv = sheet.crop((0, y0, x, y0 + h)); bg = Image.new('RGBA', pv.size, (201, 180, 138, 255)); bg.alpha_composite(pv)
    bg.resize((pv.width * 3, pv.height * 3), Image.NEAREST).save(f'{out}/places-preview.png')


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
