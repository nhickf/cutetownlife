# Draws the D-1602 vehicles (none in the packs: the summer pack's sailboat and food carts and the town pack's train
# carts don't fit) and appends them to the our-art sheet under v16 as v17. Our own art in the pack palette: every
# shape is filled flat with a darker shade under it, then the dark outline the pack uses is traced round each layer.
#
# Each ridden vehicle has four directions (down, up, right; left is right mirrored at load time) and two frames (the
# bob: body 1 px up, wheel spokes turned). A vehicle with a visible rider has two layers: `back` (drawn under the
# rider) and `front` (over the rider: handlebars, the near wheel, the sidecar, the hull). The rider is the cast sheet's
# walk frame 0 of the same direction, drawn at the `rider` offset (from the vehicle frame's top-left to the rider's
# 32 x 32 frame). Cars (multicab, jeepney) hide the driver. The kariton is pushed: the player walks, the cart sits at
# `push` from the player's frame. Boats go right and left only. Parked = frame 0 with no rider. Plus a 16 x 16 HUD
# chip icon per vehicle.
# Usage: python3 -I gen_vehicles.py <our-art-v16.png> <out-dir>
#   writes <out-dir>/our-art-v17.png, vehicles-v17.json (rects, rider and push offsets), vehicles-preview.png (4x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v16 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'k': (70, 64, 72), 'K': (140, 134, 140), 'm': (206, 206, 214), 'M': (150, 150, 164),
     'n': (40, 30, 30), 'w': (255, 248, 235), 'W': (220, 210, 190), 'y': (242, 193, 78), 'Y': (196, 140, 50),
     'r': (200, 72, 60), 'R': (150, 48, 44), 'v': (80, 120, 190), 'V': (56, 84, 146), 'e': (120, 168, 84),
     'E': (84, 124, 60), 'b': (176, 120, 72), 'B': (122, 80, 46), 'l': (214, 170, 110), 'q': (160, 210, 230),
     'Q': (110, 160, 200), 'g': (230, 160, 80), 'G': (190, 116, 56), 'p': (232, 140, 150), 'P': (190, 96, 110)}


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

    def disc(self, cx, cy, r, c):
        for yy in range(cy - r, cy + r + 1):
            for xx in range(cx - r, cx + r + 1):
                if (xx - cx) ** 2 + (yy - cy) ** 2 <= r * r + r * 0.6:
                    self.set(xx, yy, c)

    def shift(self, dy):
        out = Layer(self.w, self.h)
        for y in range(self.h):
            for x in range(self.w):
                if self.px[y][x]:
                    out.set(x, y + dy, self.px[y][x])
        return out

    def over(self, other):
        for y in range(self.h):
            for x in range(self.w):
                if other.px[y][x]:
                    self.px[y][x] = other.px[y][x]
        return self

    def outlined(self):
        out = Layer(self.w, self.h)
        out.over(self)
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


def wheel(L, cx, cy, r, f):
    L.disc(cx, cy, r, 'k')
    if r >= 3:
        L.disc(cx, cy, r - 2, 'K')
        if f == 0:
            L.line(cx - r + 2, cy, cx + r - 2, cy, 'M'); L.line(cx, cy - r + 2, cx, cy + r - 2, 'M')
        else:
            d = max(1, r - 3)
            L.line(cx - d, cy - d, cx + d, cy + d, 'M'); L.line(cx - d, cy + d, cx + d, cy - d, 'M')
    L.set(cx, cy, 'm')


def tyre(L, x, y, w, h):  # a wheel seen from the front or back
    L.rect(x, y, w, h, 'k'); L.rect(x, y + 1, 1, h - 2, 'K') if w > 1 else None


# Each builder returns {dir: (back, front)} for one frame f; the caller outlines and stacks frames.
def bicycle(f):
    b = 1 if f else 0
    s = Layer(32, 24); sf = Layer(32, 24)
    wheel(s, 7, 18, 5, f); wheel(s, 24, 18, 5, f)
    body = Layer(32, 24)
    body.line(7, 18, 13, 12, 'r'); body.line(13, 12, 14, 18, 'r'); body.line(14, 18, 7, 18, 'R')
    body.line(13, 12, 22, 12, 'r'); body.line(22, 12, 14, 18, 'R'); body.line(22, 10, 24, 18, 'M')
    body.rect(11, 10, 4, 1, 'n'); body.set(14, 18, 'm')
    sf.line(20, 9, 23, 9, 'n'); sf.set(20, 10, 'n')
    s.over(body.shift(-b)); sf = sf.shift(-b)
    d = Layer(16, 24); df = Layer(16, 24)
    tyre(df, 7, 15, 2, 9); df.line(7, 10, 7, 14, 'M'); df.line(8, 10, 8, 14, 'M')
    hb = Layer(16, 24); hb.rect(2, 10, 12, 1, 'n'); hb.rect(1, 10, 1, 2, 'k'); hb.rect(14, 10, 1, 2, 'k')
    hb.rect(6, 11, 4, 1, 'r'); df.over(hb.shift(-b))
    u = Layer(16, 24); uf = Layer(16, 24)
    uh = Layer(16, 24); uh.rect(2, 9, 12, 1, 'n'); uh.rect(1, 9, 1, 2, 'k'); uh.rect(14, 9, 1, 2, 'k'); u.over(uh.shift(-b))
    tyre(uf, 7, 15, 2, 9); uf.rect(6, 13, 4, 1, 'r'); uf.set(7, 12, 'r'); uf.set(8, 12, 'R')
    return {'right': (s, sf), 'down': (d, df), 'up': (u, uf)}


def motorcycle(f, body_c=('r', 'R')):
    b = 1 if f else 0; c, cd = body_c
    s = Layer(36, 24); sf = Layer(36, 24)
    wheel(s, 8, 18, 5, f); wheel(s, 28, 18, 5, f)
    bd = Layer(36, 24)
    bd.rect(4, 11, 9, 2, c); bd.rect(4, 13, 7, 1, cd)
    bd.rect(13, 10, 10, 5, c); bd.rect(13, 14, 10, 1, cd); bd.rect(10, 9, 9, 2, 'n')
    bd.rect(14, 15, 8, 4, 'K'); bd.rect(15, 16, 6, 2, 'k'); bd.line(6, 17, 14, 17, 'M')
    bd.rect(25, 12, 6, 1, c); bd.line(25, 9, 28, 18, 'M'); bd.rect(29, 9, 2, 2, 'y'); bd.set(3, 11, 'r')
    sf.line(23, 7, 26, 7, 'n'); sf.set(23, 8, 'n')
    s.over(bd.shift(-b)); sf = sf.shift(-b)
    d = Layer(18, 24); df = Layer(18, 24)
    tyre(df, 8, 15, 2, 9)
    fr = Layer(18, 24); fr.rect(5, 9, 8, 6, c); fr.rect(5, 14, 8, 1, cd); fr.rect(8, 10, 2, 2, 'y')
    fr.rect(1, 8, 16, 1, 'n'); fr.set(1, 6, 'm'); fr.set(1, 7, 'k'); fr.set(16, 6, 'm'); fr.set(16, 7, 'k')
    df.over(fr.shift(-b))
    u = Layer(18, 24); uf = Layer(18, 24)
    ub = Layer(18, 24); ub.rect(1, 8, 16, 1, 'n'); ub.rect(6, 9, 6, 2, 'n'); u.over(ub.shift(-b))
    tyre(uf, 8, 15, 2, 9)
    ur = Layer(18, 24); ur.rect(5, 11, 8, 3, c); ur.rect(5, 13, 8, 1, cd); ur.rect(8, 11, 2, 1, 'r')
    ur.rect(7, 14, 4, 2, 'w'); uf.over(ur.shift(-b))
    return {'right': (s, sf), 'down': (d, df), 'up': (u, uf)}


def tricycle(f):
    b = 1 if f else 0
    m = motorcycle(f, ('v', 'V'))
    # side: the sidecar on the far side (behind the bike, so the driver shows; left is the mirror), the bike in front
    s = Layer(44, 32)
    wheel(s, 30, 21, 5, f)
    body = Layer(44, 32)
    body.rect(4, 8, 32, 12, 'e'); body.rect(4, 18, 32, 2, 'E'); body.rect(4, 10, 32, 1, 'y')
    body.rect(8, 12, 18, 5, 'n'); body.rect(9, 13, 16, 3, 'k'); body.rect(28, 12, 6, 5, 'q'); body.rect(28, 16, 6, 1, 'Q')
    body.rect(2, 1, 36, 3, 'r'); body.rect(2, 3, 36, 1, 'R'); body.rect(4, 4, 1, 4, 'M'); body.rect(35, 4, 1, 4, 'M')
    body.rect(36, 14, 2, 2, 'y')
    s.over(body.shift(-b))
    s.over(_place(m['right'][0], 44, 32, 2, 8)); sf = _place(m['right'][1], 44, 32, 2, 8)
    # front (facing down): the bike's right is the viewer's left, so the sidecar sits on the left
    d = Layer(36, 32); df = Layer(36, 32)
    d.over(_place(m['down'][0], 36, 32, 17, 8)); df.over(_place(m['down'][1], 36, 32, 17, 8))
    dc = Layer(36, 32); tyre(dc, 2, 25, 3, 7); tyre(dc, 13, 25, 3, 7)
    db = Layer(36, 32); db.rect(1, 12, 16, 13, 'e'); db.rect(1, 23, 16, 2, 'E'); db.rect(3, 13, 12, 5, 'q')
    db.rect(3, 17, 12, 1, 'Q'); db.rect(1, 20, 16, 1, 'y'); db.rect(2, 21, 2, 2, 'y'); db.rect(14, 21, 2, 2, 'y')
    db.rect(0, 8, 18, 3, 'r'); db.rect(0, 10, 18, 1, 'R'); dc.over(db.shift(-b)); d.over(dc)
    u = Layer(36, 32); uf = Layer(36, 32)
    u.over(_place(m['up'][0], 36, 32, 1, 8)); uf.over(_place(m['up'][1], 36, 32, 1, 8))
    uc = Layer(36, 32); tyre(uc, 21, 25, 3, 7); tyre(uc, 32, 25, 3, 7)
    ub = Layer(36, 32); ub.rect(19, 12, 16, 13, 'e'); ub.rect(19, 23, 16, 2, 'E'); ub.rect(21, 14, 12, 6, 'n')
    ub.rect(22, 15, 10, 4, 'k'); ub.rect(19, 21, 16, 1, 'y'); ub.rect(20, 22, 2, 1, 'r'); ub.rect(32, 22, 2, 1, 'r')
    ub.rect(18, 8, 18, 3, 'r'); ub.rect(18, 10, 18, 1, 'R'); uc.over(ub.shift(-b)); u.over(uc)
    return {'right': (s, sf), 'down': (d, df), 'up': (u, uf)}


def _place(L, w, h, x, y):
    out = Layer(w, h)
    for yy in range(L.h):
        for xx in range(L.w):
            if L.px[yy][xx]:
                out.set(xx + x, yy + y, L.px[yy][xx])
    return out


def multicab(f):
    b = 1 if f else 0
    s = Layer(48, 32); wheel(s, 11, 26, 5, f); wheel(s, 37, 26, 5, f)
    bd = Layer(48, 32)
    bd.rect(2, 13, 44, 11, 'w'); bd.rect(2, 22, 44, 2, 'W'); bd.rect(2, 18, 44, 1, 'v')
    bd.rect(18, 5, 26, 8, 'w'); bd.rect(20, 7, 10, 5, 'q'); bd.rect(32, 7, 9, 5, 'q'); bd.rect(20, 11, 21, 1, 'Q')
    bd.line(44, 6, 46, 13, 'q'); bd.rect(2, 10, 15, 3, 'B'); bd.rect(2, 9, 15, 1, 'b')
    bd.rect(45, 15, 2, 2, 'y'); bd.rect(1, 15, 1, 2, 'r'); bd.rect(1, 23, 46, 1, 'M')
    s.over(bd.shift(-b))
    d = Layer(28, 32); tyre(d, 3, 26, 4, 6); tyre(d, 21, 26, 4, 6)
    db = Layer(28, 32); db.rect(2, 7, 24, 19, 'w'); db.rect(2, 24, 24, 2, 'W'); db.rect(4, 9, 20, 7, 'q')
    db.rect(4, 15, 20, 1, 'Q'); db.rect(3, 18, 4, 2, 'y'); db.rect(21, 18, 4, 2, 'y'); db.rect(9, 18, 10, 3, 'M')
    db.rect(2, 22, 24, 1, 'v'); db.rect(1, 25, 26, 1, 'M'); d.over(db.shift(-b))
    u = Layer(28, 32); tyre(u, 3, 26, 4, 6); tyre(u, 21, 26, 4, 6)
    ub = Layer(28, 32); ub.rect(2, 7, 24, 19, 'w'); ub.rect(2, 24, 24, 2, 'W'); ub.rect(5, 9, 18, 5, 'q')
    ub.rect(4, 15, 20, 7, 'B'); ub.rect(4, 15, 20, 1, 'b'); ub.rect(3, 22, 3, 2, 'r'); ub.rect(22, 22, 3, 2, 'r')
    ub.rect(11, 22, 6, 2, 'w'); ub.rect(1, 25, 26, 1, 'M'); u.over(ub.shift(-b))
    return {'right': (s, None), 'down': (d, None), 'up': (u, None)}


def jeepney(f):
    b = 1 if f else 0
    s = Layer(64, 36); wheel(s, 13, 29, 6, f); wheel(s, 50, 29, 6, f)
    bd = Layer(64, 36)
    bd.rect(2, 8, 50, 20, 'm'); bd.rect(2, 26, 50, 2, 'M'); bd.rect(2, 4, 52, 4, 'v'); bd.rect(2, 7, 52, 1, 'V')
    for x in range(5, 46, 7):
        bd.rect(x, 10, 5, 6, 'n'); bd.rect(x, 15, 5, 1, 'k')
    bd.rect(2, 18, 50, 2, 'r'); bd.rect(2, 21, 50, 1, 'y'); bd.rect(48, 9, 4, 7, 'q')
    bd.rect(52, 14, 10, 12, 'm'); bd.rect(52, 24, 10, 2, 'M'); bd.rect(60, 16, 2, 6, 'K'); bd.rect(61, 15, 2, 2, 'y')
    bd.rect(54, 11, 2, 3, 'y'); bd.rect(1, 27, 62, 1, 'M'); bd.rect(4, 2, 46, 2, 'B')
    s.over(bd.shift(-b))
    d = Layer(32, 36); tyre(d, 3, 29, 4, 7); tyre(d, 25, 29, 4, 7)
    db = Layer(32, 36); db.rect(2, 4, 28, 4, 'v'); db.rect(2, 7, 28, 1, 'V'); db.rect(3, 8, 26, 6, 'q')
    db.rect(3, 13, 26, 1, 'Q'); db.rect(8, 8, 16, 2, 'w'); db.rect(2, 14, 28, 13, 'm'); db.rect(2, 25, 28, 2, 'M')
    db.rect(9, 16, 14, 8, 'K'); [db.rect(10 + 2 * i, 16, 1, 8, 'M') for i in range(7)]
    db.rect(3, 17, 4, 3, 'y'); db.rect(25, 17, 4, 3, 'y'); db.rect(15, 12, 2, 3, 'm'); db.rect(14, 11, 4, 1, 'M')
    db.rect(1, 27, 30, 1, 'M'); db.rect(4, 2, 24, 2, 'B'); d.over(db.shift(-b))
    u = Layer(32, 36); tyre(u, 3, 29, 4, 7); tyre(u, 25, 29, 4, 7)
    ub = Layer(32, 36); ub.rect(2, 4, 28, 4, 'v'); ub.rect(2, 7, 28, 1, 'V'); ub.rect(2, 8, 28, 19, 'm')
    ub.rect(2, 25, 28, 2, 'M'); ub.rect(9, 9, 14, 16, 'n'); ub.rect(10, 10, 12, 14, 'k'); ub.rect(9, 25, 14, 2, 'K')
    ub.rect(3, 20, 3, 3, 'r'); ub.rect(26, 20, 3, 3, 'r'); ub.rect(2, 16, 7, 2, 'r'); ub.rect(23, 16, 7, 2, 'r')
    ub.rect(1, 27, 30, 1, 'M'); ub.rect(4, 2, 24, 2, 'B'); u.over(ub.shift(-b))
    return {'right': (s, None), 'down': (d, None), 'up': (u, None)}


def kariton(f):
    b = 1 if f else 0
    s = Layer(24, 16); wheel(s, 9, 12, 3, f)
    bd = Layer(24, 16); bd.rect(2, 4, 15, 6, 'b'); bd.rect(2, 9, 15, 1, 'B'); bd.rect(2, 6, 15, 1, 'B')
    bd.rect(2, 2, 2, 2, 'b'); bd.rect(15, 2, 2, 2, 'b'); bd.line(1, 5, 0, 8, 'l')
    bd.line(17, 6, 22, 8, 'l'); bd.line(17, 7, 22, 9, 'B'); s.over(bd.shift(-b))
    d = Layer(16, 16); tyre(d, 1, 9, 2, 6); tyre(d, 13, 9, 2, 6)
    db = Layer(16, 16); db.rect(3, 4, 10, 7, 'b'); db.rect(3, 7, 10, 1, 'B'); db.rect(3, 10, 10, 1, 'B')
    db.rect(3, 2, 10, 2, 'l'); d.over(db.shift(-b))
    u = Layer(16, 16); tyre(u, 1, 9, 2, 6); tyre(u, 13, 9, 2, 6)
    ub = Layer(16, 16); ub.rect(3, 3, 10, 8, 'b'); ub.rect(3, 6, 10, 1, 'B'); ub.rect(3, 10, 10, 1, 'B')
    ub.rect(4, 11, 1, 4, 'l'); ub.rect(11, 11, 1, 4, 'l'); ub.rect(4, 14, 8, 1, 'l'); u.over(ub.shift(-b))
    return {'right': (s, None), 'down': (d, None), 'up': (u, None)}


def bangka(f, motor):
    w, h = (56, 20) if motor else (48, 16)
    b = 1 if f else 0; back = Layer(w, h); front = Layer(w, h)
    # the far outrigger float (behind the hull), then the near one in front
    back.rect(4, h - 12, w - 8, 1, 'l'); back.line(10, h - 11, 12, h - 8, 'B'); back.line(w - 12, h - 11, w - 14, h - 8, 'B')
    if motor:
        back.rect(16, 1, 22, 2, 'r'); back.rect(16, 3, 22, 1, 'R'); back.rect(17, 4, 1, 8, 'M'); back.rect(36, 4, 1, 8, 'M')
    hull = Layer(w, h)
    hull.rect(4, h - 9, w - 8, 4, 'w'); hull.rect(4, h - 6, w - 8, 1, 'W'); hull.rect(4, h - 9, w - 8, 1, 'v')
    hull.line(w - 5, h - 9, w - 1, h - 12, 'w'); hull.line(4, h - 9, 1, h - 11, 'w'); hull.rect(6, h - 7, w - 12, 1, 'r')
    if motor:
        hull.rect(1, h - 10, 4, 3, 'K'); hull.rect(1, h - 10, 4, 1, 'k'); hull.line(0, h - 7, 0, h - 4, 'M')
    front.over(hull.shift(-b))
    fl = Layer(w, h); fl.rect(2, h - 2, w - 4, 1, 'l'); fl.line(10, h - 5, 12, h - 2, 'B'); fl.line(w - 12, h - 5, w - 14, h - 2, 'B')
    front.over(fl)
    return {'right': (back, front)}


def icon(kind):
    L = Layer(16, 16)
    if kind == 'bicycle':
        wheel(L, 4, 11, 3, 0); wheel(L, 12, 11, 3, 0); L.line(4, 11, 7, 7, 'r'); L.line(7, 7, 11, 7, 'r')
        L.line(11, 7, 8, 11, 'R'); L.line(11, 5, 12, 11, 'M'); L.rect(6, 6, 2, 1, 'n'); L.rect(10, 5, 2, 1, 'n')
    elif kind == 'motorcycle':
        wheel(L, 4, 11, 3, 0); wheel(L, 12, 11, 3, 0); L.rect(5, 7, 6, 3, 'r'); L.rect(4, 6, 4, 1, 'n')
        L.line(11, 5, 12, 11, 'M'); L.rect(12, 6, 2, 1, 'y'); L.rect(6, 10, 4, 2, 'K')
    elif kind == 'tricycle':
        L.rect(1, 5, 13, 7, 'e'); L.rect(1, 3, 14, 2, 'r'); L.rect(3, 6, 6, 3, 'n'); L.rect(10, 6, 3, 3, 'q')
        L.rect(1, 10, 13, 1, 'E'); wheel(L, 11, 12, 2, 0); wheel(L, 4, 12, 2, 0)
    elif kind == 'multicab':
        L.rect(1, 6, 14, 6, 'w'); L.rect(7, 3, 7, 3, 'w'); L.rect(8, 4, 5, 2, 'q'); L.rect(1, 9, 14, 1, 'v')
        L.rect(1, 5, 6, 1, 'B'); wheel(L, 4, 12, 2, 0); wheel(L, 12, 12, 2, 0)
    elif kind == 'jeepney':
        L.rect(0, 4, 13, 7, 'm'); L.rect(0, 3, 13, 1, 'v'); [L.rect(1 + 3 * i, 5, 2, 2, 'n') for i in range(4)]
        L.rect(0, 8, 13, 1, 'r'); L.rect(13, 7, 3, 4, 'm'); L.rect(15, 8, 1, 2, 'y'); wheel(L, 3, 12, 2, 0)
        wheel(L, 12, 12, 2, 0)
    elif kind == 'kariton':
        L.rect(2, 5, 9, 5, 'b'); L.rect(2, 7, 9, 1, 'B'); L.line(11, 6, 15, 8, 'l'); wheel(L, 6, 11, 3, 0)
    elif kind == 'bangka':
        L.rect(2, 7, 12, 3, 'w'); L.rect(2, 7, 12, 1, 'v'); L.line(14, 7, 15, 5, 'w'); L.line(2, 7, 0, 6, 'w')
        L.rect(1, 12, 14, 1, 'l'); L.line(4, 10, 5, 12, 'B'); L.line(11, 10, 10, 12, 'B'); L.rect(3, 4, 10, 1, 'l')
    elif kind == 'motor-bangka':
        L.rect(2, 8, 12, 3, 'w'); L.rect(2, 8, 12, 1, 'v'); L.line(14, 8, 15, 6, 'w'); L.rect(4, 3, 8, 1, 'r')
        L.rect(4, 4, 1, 4, 'M'); L.rect(11, 4, 1, 4, 'M'); L.rect(0, 7, 2, 3, 'K'); L.rect(1, 13, 14, 1, 'l')
    return L.outlined()


VEHICLES = [  # id, builder, rider offset per direction (None: hidden driver), push offset per direction
    ('kariton', kariton, None, {'right': [16, 14], 'down': [8, 20], 'up': [8, -4]}),
    ('bicycle', bicycle, {'right': [-3, -13], 'down': [-8, -11], 'up': [-8, -12]}, None),
    ('motorcycle', motorcycle, {'right': [-3, -15], 'down': [-7, -12], 'up': [-7, -12]}, None),
    ('tricycle', tricycle, {'right': [-1, -7], 'down': [10, -4], 'up': [-6, -4]}, None),
    ('multicab', multicab, None, None),
    ('jeepney', jeepney, None, None),
    ('bangka', lambda f: bangka(f, False), {'right': [12, -18]}, None),
    ('motor-bangka', lambda f: bangka(f, True), {'right': [20, -15]}, None),
]


def main(src, out):
    prev = Image.open(src).convert('RGBA'); y0 = prev.height
    items = []  # (name, image)
    meta = {}
    for vid, build, rider, push in VEHICLES:
        frames = [build(0), build(1)]
        m = {'directions': list(frames[0].keys()) + (['left (right mirrored)'] if 'right' in frames[0] else []),
             'layers': ['back', 'front'] if frames[0][next(iter(frames[0]))][1] is not None else ['back']}
        if rider: m['rider'] = rider
        if push: m['push'] = push
        meta[vid] = m
        for d in frames[0]:
            for f in (0, 1):
                back, front = frames[f][d]
                items.append((f'vehicle-{vid}-{d}-{f}-back', back.outlined().image()))
                if front is not None:
                    items.append((f'vehicle-{vid}-{d}-{f}-front', front.outlined().image()))
        items.append((f'vehicle-{vid}-icon', icon(vid).image()))
    width = max(prev.width, 512); x = 0; y = y0; row_h = 0; rects = {}
    placed = []
    for name, im in items:
        if x + im.width > width:
            x = 0; y += row_h + 1; row_h = 0
        placed.append((name, im, x, y)); rects[name] = {'x': x, 'y': y, 'w': im.width, 'h': im.height}
        x += im.width + 1; row_h = max(row_h, im.height)
    sheet = Image.new('RGBA', (width, y + row_h), (0, 0, 0, 0)); sheet.alpha_composite(prev, (0, 0))
    for name, im, px, py in placed:
        sheet.alpha_composite(im, (px, py))
    sheet.save(f'{out}/our-art-v17.png')
    json.dump({'sprites': rects, 'vehicles': meta}, open(f'{out}/vehicles-v17.json', 'w'), indent=1)
    pv = sheet.crop((0, y0, width, y + row_h)); bg = Image.new('RGBA', pv.size, (201, 180, 138, 255)); bg.alpha_composite(pv)
    bg.resize((pv.width * 3, pv.height * 3), Image.NEAREST).save(f'{out}/vehicles-preview.png')


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
