# CTL-879 (v23): draws the ambient life (a sparrow perched and flying, a butterfly, a firefly, a hen pecking, a lit window,
# the cat and the dog asleep; our own art, pack palette, dark outline, light from the top-left) and appends it as one
# row under v22 of the our-art sheet. Pure python (zlib), no PIL.
# Usage: python3 -I gen_life.py   (run from anywhere; paths are relative to this file)
#   reads docs/design/atlas/our-art-v22.png + .json, writes our-art-v23.png + our-art-v23.json
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v22 art).
import json, os, struct, zlib

ATLAS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'atlas')
OLD, NEW = 22, 23

def read_png(path):
    d = open(path, 'rb').read(); p = 8; idat = b''
    while p < len(d):
        n, t = struct.unpack('>I4s', d[p:p + 8])
        if t == b'IHDR': w, h = struct.unpack('>II', d[p + 8:p + 16])
        elif t == b'IDAT': idat += d[p + 8:p + 8 + n]
        p += 12 + n
    raw = zlib.decompress(idat); st = w * 4; rows = []; prev = bytearray(st); o = 0
    for _ in range(h):
        f = raw[o]; l = bytearray(raw[o + 1:o + 1 + st]); o += st + 1
        for i in range(st):
            a = l[i - 4] if i >= 4 else 0; b = prev[i]; c = prev[i - 4] if i >= 4 else 0
            if f == 1: l[i] = (l[i] + a) & 255
            elif f == 2: l[i] = (l[i] + b) & 255
            elif f == 3: l[i] = (l[i] + (a + b) // 2) & 255
            elif f == 4:
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                l[i] = (l[i] + (a if pa <= pb and pa <= pc else (b if pb <= pc else c))) & 255
        rows.append(l); prev = l
    return w, h, rows

def write_png(path, w, h, rows):
    def chunk(t, b): return struct.pack('>I', len(b)) + t + b + struct.pack('>I', zlib.crc32(t + b) & 0xffffffff)
    raw = b''.join(b'\0' + bytes(r) for r in rows)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))

# pack palette (the cat and dog use the same colours as Pet/Cat and Pet/Dog)
O = (59, 42, 38)
C = {'o': O, 'A': O, 'B': (140, 134, 140), 'C': (40, 30, 30), 'D': (232, 140, 150), 'E': (255, 248, 235),
     'F': (196, 120, 60), 'G': (230, 160, 80),
     'b': (160, 112, 70), 'd': (104, 68, 42), 'c': (226, 206, 170), 'Y': (242, 193, 78), 'k': (40, 30, 30),
     'y': (250, 236, 150), 'Z': (222, 190, 90), 'w': (255, 248, 235), 's': (214, 204, 190), 'r': (200, 72, 60),
     'p': (176, 60, 52)}

def spr(rows, w=None, h=None):
    """ASCII rows -> list of rows of RGBA tuples; '.' transparent."""
    w = w or len(rows[0]); h = h or len(rows)
    assert len(rows) == h and all(len(r) == w for r in rows), [len(r) for r in rows]
    return [[(0, 0, 0, 0) if ch == '.' else C[ch] + (255,) for ch in r] for r in rows]

def blank(w, h): return [[(0, 0, 0, 0)] * w for _ in range(h)]

def bird():
    stand = ["........",
             "....oo..",
             "...obkY.",
             "..obbbo.",
             ".odbbcco",
             ".oddbcco",
             "..oooco.",
             "...o.o.."]
    peck = ["........",
            "........",
            "...oo...",
            "..obbo..",
            ".odbbbo.",
            ".oddbcok",
            "..oooccY",
            "...o.o.."]
    return [spr(stand), spr(peck)]

def bird_fly():
    up = ["..d.....", "..dd.oo.", ".odd.obY", ".oddbbo.", "..obccco", "..oooco.", "........", "........"]
    down = ["........", "....oo..", "....obkY", ".obbbbo.", ".oddbcco", ".oddd.o.", "..odd...", "...d...."]
    return [spr(up), spr(down)]

def butterfly():
    open_ = ["........",
             "oo....oo",
             "oyo..oyo",
             "oyyooyyo",
             "oyyooyyo",
             ".oyooyo.",
             "..o..o..",
             "........"]
    closed = ["........",
              "...oo...",
              "..oyyo..",
              "..oyyo..",
              "..oyZo..",
              "..oyyo..",
              "...oo...",
              "........"]
    return [spr(open_), spr(closed)]

def firefly():
    out = []
    glow = (205, 240, 90)
    def put(g, x, y, a, col=glow): g[y][x] = col + (a,)
    for f in range(4):
        g = blank(8, 8)
        if f == 0: put(g, 4, 4, 255, (240, 255, 140))
        elif f == 1:
            put(g, 3, 4, 255, (240, 255, 140)); put(g, 4, 4, 255, (240, 255, 140))
        elif f == 2:
            for x in range(2, 6):
                for y in range(2, 6):
                    if (x in (3, 4)) or (y in (3, 4)): put(g, x, y, 70)
            put(g, 3, 4, 255, (240, 255, 140)); put(g, 4, 4, 255, (240, 255, 140)); put(g, 3, 3, 150); put(g, 4, 3, 150)
            put(g, 3, 5, 150); put(g, 4, 5, 150)
        else:
            for (x, y) in [(3, 3), (4, 3), (3, 5), (4, 5), (2, 4), (5, 4)]: put(g, x, y, 110)
            put(g, 3, 4, 255, (240, 255, 140)); put(g, 4, 4, 255, (240, 255, 140))
        out.append(g)
    return out

def chicken():
    stand = ["................",
             "................",
             "........oro.....",
             "........orro....",
             ".......owwkYY...",
             ".......owwwro...",
             "..o....owwwo....",
             ".owo..owwwwwo...",
             ".owwooowwwwwo...",
             "..owwwwwwwwwo...",
             "..oswwwwwwwso...",
             "...osswwwwsso...",
             "....oosssoo.....",
             ".....oYoYo......",
             ".....YY.YY......",
             "................"]
    # peck: the head is down at the front, the comb forward
    peck = ["................",
            "................",
            "................",
            "................",
            "..o.............",
            ".owo..oowwoo....",
            ".owwooowwwwwo...",
            ".owwwwwwwwwwo...",
            "..owwwwwwwwwoo..",
            "..oswwwwwwwwwoY.",
            "..osswwwwwswokY.",
            "...osswwwsso.YY.",
            "....oosssoo.....",
            ".....oYoYo......",
            ".....YY.YY......",
            "................"]
    return [spr(stand), spr(peck)]

def window_glow():
    g = blank(8, 8)
    for y in range(8):
        for x in range(8):
            edge = min(x, y, 7 - x, 7 - y)
            if edge == 0:
                if (x in (0, 7)) and (y in (0, 7)): continue
                a = 70
            elif edge == 1: a = 170
            else: a = 205
            t = y / 7.0
            col = (255, int(224 - 60 * t), int(120 - 50 * t))
            g[y][x] = col + (a,)
    for y in range(2, 6):  # a soft mullion: the frame's cross, a little darker
        g[y][3] = (250, 170, 80, 150); g[y][4] = (250, 170, 80, 150)
    return [g]

def cat_asleep():
    return [spr(["................",
                 "................",
                 "................",
                 "................",
                 "................",
                 "................",
                 "................",
                 "..A.A...........",
                 ".ABABAAAAA......",
                 ".ABBBBBBBBAA....",
                 ".ACBCBBEBBBBAA..",
                 ".ADBBBBEBBBBBA..",
                 ".ABBBBBBBBBBBBA.",
                 ".ABBBBBBBBBBBBA.",
                 "..AAAAAAAAAAAA..",
                 "................"])]

def dog_asleep():
    return [spr(["................",
                 "................",
                 "................",
                 "................",
                 "................",
                 "................",
                 "................",
                 "................",
                 "..AA............",
                 ".AFGAAAAAA......",
                 ".AFGGGGGGGAA....",
                 ".AGCGGGGEEGGAA..",
                 ".AGDGGGGEEGGGGA.",
                 ".AGGGGGGGGGGGA..",
                 ".AFGFAAAAAAAAA..",
                 "................"])]

# name, frames, frameMs (1 = a still sprite: no "frames" key)
SPRITES = [('Life/Bird', bird(), 400), ('Life/Bird fly', bird_fly(), 120), ('Life/Butterfly', butterfly(), 160),
           ('Life/Firefly', firefly(), 200), ('Life/Chicken', chicken(), 500), ('Life/Window glow', window_glow(), 0),
           ('Life/Cat asleep', cat_asleep(), 0), ('Life/Dog asleep', dog_asleep(), 0)]

if __name__ == '__main__':
    W0, H0, rows = read_png(f'{ATLAS}/our-art-v{OLD}.png')
    old = json.load(open(f'{ATLAS}/our-art-v{OLD}.json'))
    row_y = H0  # the new row goes under the image's bottom
    row_h = max(fr[0].__len__() for _, fr, _ in SPRITES)
    total_w = sum(len(fr) * len(fr[0][0]) for _, fr, _ in SPRITES)
    assert total_w <= W0
    rows = [bytearray(r) for r in rows] + [bytearray(W0 * 4) for _ in range(row_h)]
    rects, x = {}, 0
    for name, frames, ms in SPRITES:
        h, w = len(frames[0]), len(frames[0][0])
        for i, g in enumerate(frames):
            for yy in range(h):
                for xx in range(w):
                    rows[row_y + yy][(x + i * w + xx) * 4:(x + i * w + xx) * 4 + 4] = bytes(g[yy][xx])
        r = {'x': x, 'y': row_y, 'w': w * len(frames), 'h': h}
        if len(frames) > 1: r['frames'] = len(frames); r['frameMs'] = ms
        rects[name] = r
        x += w * len(frames)
    write_png(f'{ATLAS}/our-art-v{NEW}.png', W0, H0 + row_h, rows)
    note = old['note'] + (f' v{NEW} adds the CTL-879 ambient life (a bird perched and flying, a butterfly, a firefly, a hen '
                          f'pecking, a lit window, the cat and the dog asleep; drawn by docs/design/tools/gen_life.py) in a '
                          f'row under v{OLD} at y {row_y}; earlier rects are unchanged.')
    out = dict(old); out['version'] = NEW; out['image'] = f'our-art-v{NEW}.png'; out['note'] = note
    out['sprites'] = dict(old['sprites']); out['sprites'].update(rects)
    json.dump(out, open(f'{ATLAS}/our-art-v{NEW}.json', 'w'), indent=1)
    print(row_y, rects)
