# CTL-873 (v22): draws the nine world props that drew as coloured boxes (our own art, pack palette, dark outline,
# light from the top-left) and appends them as one row under v21 of the our-art sheet.
# Usage: python3 -I gen_props.py <our-art-v21.png> <out-dir> <preview.png>
#   writes <out-dir>/our-art-v22.png, <out-dir>/our-art-v22.json (v21's rects unchanged + the nine) and a 6x preview
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v21 art).
import json, sys
from PIL import Image

O = (59, 42, 38)
C = {'o': O, 'W': (140, 94, 60), 'w': (106, 70, 44), 'L': (176, 124, 78), 'c': (242, 230, 201), 'C': (201, 180, 138),
     'r': (200, 72, 60), 'R': (150, 48, 44), 'y': (242, 193, 78), 'Y': (196, 140, 50), 'g': (150, 152, 158),
     'G': (112, 114, 122), 'l': (190, 192, 198), 'k': (74, 76, 84), 'n': (240, 140, 50), 'N': (250, 210, 90),
     'b': (90, 155, 224), 'B': (56, 104, 168), 'v': (96, 160, 80), 'V': (62, 116, 58), 'p': (216, 126, 130),
     't': (236, 224, 190), 'd': (170, 120, 70), 'h': (232, 196, 110)}

class Cv:
    def __init__(s, w, h): s.w, s.h, s.g = w, h, [['.'] * w for _ in range(h)]
    def px(s, x, y, ch):
        if 0 <= x < s.w and 0 <= y < s.h: s.g[y][x] = ch
    def r(s, x0, y0, x1, y1, ch):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1): s.px(x, y, ch)
    def box(s, x0, y0, x1, y1, fill, hi=None, lo=None):  # outlined box, top-left light, bottom-right shade
        s.r(x0, y0, x1, y1, 'o'); s.r(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill)
        if hi: s.r(x0 + 1, y0 + 1, x1 - 1, y0 + 1, hi); s.r(x0 + 1, y0 + 1, x0 + 1, y1 - 1, hi)
        if lo: s.r(x0 + 1, y1 - 1, x1 - 1, y1 - 1, lo); s.r(x1 - 1, y0 + 1, x1 - 1, y1 - 1, lo)
    def pts(s, ch, *p):
        for x, y in p: s.px(x, y, ch)

def stall():
    c = Cv(32, 32)
    c.box(3, 8, 5, 31, 'W', 'L', 'w'); c.box(26, 8, 28, 31, 'W', 'L', 'w')     # posts
    c.box(1, 20, 30, 31, 'W', 'L', 'w')                                        # counter
    c.r(2, 22, 29, 22, 'w'); c.r(2, 26, 29, 26, 'w'); c.r(2, 21, 29, 21, 'L')    # planks
    c.r(2, 24, 29, 24, 'W'); c.r(2, 28, 29, 28, 'W')
    c.box(4, 15, 12, 20, 'd', 'h', 'w'); c.r(5, 17, 11, 17, 'w')                 # crate
    for x in (5, 7, 9): c.box(x, 12, x + 2, 15, 'r', 'p', 'R')                   # tomatoes
    c.box(14, 16, 20, 20, 'v', 'v', 'V'); c.pts('V', (16, 17), (18, 18))         # greens
    c.box(22, 14, 28, 20, 'd', 'h', 'w'); c.r(23, 17, 27, 17, 'w')               # crate
    c.pts('y', (24, 12), (26, 12), (23, 13), (25, 13), (27, 13)); c.pts('Y', (25, 12), (24, 13), (26, 13))  # corn
    c.r(0, 1, 31, 8, 'o')                                                      # awning
    for x in range(1, 31):
        col = 'r' if (x // 4) % 2 == 0 else 'c'
        c.r(x, 2, x, 7, col)
        c.px(x, 9 + (0 if (x // 2) % 2 == 0 else 1) - 0, 'o')
    for x in range(0, 32, 4): c.r(x, 2, x, 2, 'o') if False else None
    for x in range(1, 31):
        col = 'r' if (x // 4) % 2 == 0 else 'c'
        c.px(x, 8, col)
        if (x // 2) % 2 == 0: c.px(x, 9, col); c.px(x, 10, 'o')
        else: c.px(x, 9, 'o')
        if (x // 2) % 2 == 0 and False: pass
    c.r(1, 2, 30, 2, 'o'); c.r(1, 3, 30, 3, 'o')
    for x in range(1, 30):
        c.px(x, 3, 'R' if (x // 4) % 2 == 0 else 'C')
    c.r(2, 4, 29, 4, 'o'); c.r(2, 4, 29, 4, 'o')
    for x in range(2, 30): c.px(x, 4, 'r' if (x // 4) % 2 == 0 else 'c')
    return c

def jeep_stop():
    c = Cv(32, 32)
    c.box(3, 10, 5, 31, 'W', 'L', 'w'); c.box(26, 10, 28, 31, 'W', 'L', 'w')   # posts
    c.r(6, 11, 25, 22, 'C')                                                     # back wall shade
    c.r(6, 11, 25, 11, 'G')
    c.box(0, 2, 31, 10, 'b', 'b', 'B')                                          # roof
    c.r(1, 6, 30, 6, 'B'); c.r(1, 9, 30, 9, 'B')
    c.r(0, 2, 31, 2, 'o'); c.r(1, 3, 30, 3, 'l')
    for x in range(2, 30, 4): c.r(x, 4, x, 4, 'B')
    # round sign with a tiny jeep
    c.r(15, 12, 16, 17, 'w')
    c.box(10, 12, 21, 21, 'c', 'c', 'C')
    c.r(11, 13, 20, 20, 'b'); c.r(11, 13, 20, 13, 'B')
    c.r(12, 17, 19, 18, 'c'); c.r(13, 16, 17, 16, 'c'); c.pts('o', (14, 16), (16, 16), (13, 19), (18, 19))
    c.r(12, 15, 12, 15, 'b')
    # bench
    c.box(6, 24, 25, 26, 'L', 'h', 'W'); c.r(7, 26, 7, 29, 'w'); c.r(24, 26, 24, 29, 'w')
    c.r(6, 27, 8, 27, 'o') if False else None
    c.r(7, 27, 7, 30, 'o'); c.r(24, 27, 24, 30, 'o')
    c.r(6, 30, 8, 30, 'o'); c.r(23, 30, 25, 30, 'o')
    return c

def blacksmith():
    c = Cv(32, 32)
    # stone forge with chimney
    c.box(4, 2, 12, 16, 'g', 'l', 'G')
    for y in (6, 10, 14): c.r(5, y, 11, y, 'G')
    c.pts('G', (8, 4), (7, 8), (9, 12), (6, 12))
    c.box(1, 14, 20, 31, 'g', 'l', 'G')
    for y in (18, 22, 26): c.r(2, y, 19, y, 'G')
    for x, y in [(6, 16), (12, 16), (4, 20), (10, 20), (16, 20), (7, 24), (13, 24), (4, 28), (10, 28), (16, 28)]:
        c.r(x, y, x, y + 1, 'G')
    c.r(5, 18, 16, 28, 'o')                                                     # the mouth
    c.r(6, 19, 15, 27, 'k'); c.r(7, 22, 14, 27, 'R'); c.r(8, 23, 13, 27, 'n'); c.r(9, 25, 12, 27, 'N')
    c.pts('N', (10, 22), (12, 22), (11, 21)); c.pts('n', (7, 20), (14, 20))
    c.r(3, 29, 18, 31, 'o'); c.r(4, 29, 17, 30, 'G')
    # anvil
    c.r(22, 20, 30, 22, 'o'); c.r(23, 21, 29, 21, 'l'); c.pts('o', (30, 21), (31, 21))   # horn
    c.r(22, 19, 28, 24, 'o'); c.r(23, 20, 27, 22, 'g'); c.r(23, 20, 27, 20, 'l')
    c.r(24, 23, 27, 27, 'o'); c.r(25, 23, 26, 27, 'G')
    c.r(22, 28, 29, 31, 'o'); c.r(23, 28, 28, 30, 'W'); c.r(23, 28, 28, 28, 'L')      # stump
    return c

def junkshop():
    c = Cv(32, 32)
    # sign board on a post, top-left
    c.r(5, 12, 6, 31, 'o'); c.r(5, 13, 5, 30, 'W')
    c.box(1, 2, 15, 12, 'W', 'L', 'w'); c.r(3, 5, 5, 5, 'o'); c.r(7, 5, 9, 5, 'o'); c.r(11, 5, 13, 5, 'o')
    c.r(3, 8, 8, 8, 'o'); c.r(10, 8, 13, 8, 'o')
    # metal sheet leaning
    c.box(17, 6, 29, 24, 'g', 'l', 'G'); c.r(19, 9, 27, 9, 'G'); c.r(19, 14, 27, 14, 'G'); c.r(19, 19, 27, 19, 'G')
    c.pts('k', (19, 8), (27, 8), (19, 21), (27, 21)); c.pts('R', (22, 16), (23, 16), (23, 17), (24, 17), (22, 11))
    # tyre
    c.r(4, 19, 14, 29, 'o'); c.r(5, 20, 13, 28, 'k'); c.r(8, 23, 10, 25, 'o')
    c.pts('G', (6, 21), (7, 20), (8, 20), (5, 22), (5, 23)); c.r(9, 24, 9, 24, 'G')
    # bottles
    c.box(16, 24, 19, 31, 'v', 'v', 'V'); c.r(17, 22, 18, 24, 'o'); c.pts('V', (17, 23))
    c.box(21, 26, 24, 31, 'b', 'b', 'B'); c.r(22, 24, 23, 26, 'o'); c.pts('B', (22, 25))
    c.box(26, 25, 30, 31, 'y', 'h', 'Y'); c.r(27, 23, 29, 25, 'o'); c.px(28, 24, 'Y')
    c.r(1, 30, 31, 31, 'o') if False else None
    c.r(14, 30, 15, 30, 'G'); c.r(12, 30, 14, 31, 'o')
    return c

def coop_door():
    c = Cv(32, 24)
    c.r(0, 0, 31, 3, 'o')                                                         # roof edge
    c.r(1, 0, 30, 2, 'R'); c.r(1, 0, 30, 0, 'r'); c.r(1, 3, 30, 3, 'w')
    c.r(1, 1, 30, 1, 'r')
    for x in range(3, 30, 4): c.px(x, 2, 'o')
    c.box(1, 4, 30, 21, 'W', 'L', 'w')                                            # front wall
    for x in range(5, 30, 4): c.r(x, 5, x, 20, 'w')
    c.box(10, 8, 21, 21, 'o', None, None); c.r(11, 9, 20, 21, 'k'); c.r(11, 9, 20, 9, 'G')
    c.r(12, 12, 19, 21, 'W'); c.r(12, 12, 19, 12, 'L'); c.r(15, 12, 16, 21, 'w'); c.pts('y', (18, 17))
    c.box(2, 6, 7, 11, 'o', None, None); c.r(3, 7, 6, 10, 'y'); c.pts('Y', (4, 8), (5, 9))   # a little window
    c.r(12, 21, 19, 23, 'o'); c.r(13, 22, 18, 23, 'd'); c.pts('w', (14, 22), (16, 22))      # ramp
    for x in (14, 17): c.r(x, 23, x, 23, 'w')
    c.pts('y', (1, 22), (2, 21), (3, 22), (4, 23), (6, 22), (7, 23), (24, 22), (25, 21), (26, 23), (28, 22), (29, 23))
    c.pts('Y', (3, 23), (5, 23), (27, 23), (25, 23))
    c.r(1, 21, 30, 21, 'o'); c.r(12, 21, 19, 21, 'd')
    return c

def pen_gate():
    c = Cv(32, 16)
    for x in (0, 28): c.box(x, 1, x + 3, 15, 'W', 'L', 'w')                       # gate posts
    for x in (0, 28): c.r(x, 0, x + 3, 0, 'o')
    c.box(3, 3, 28, 6, 'L', 'h', 'W'); c.box(3, 9, 28, 12, 'L', 'h', 'W')         # rails
    c.box(14, 3, 17, 12, 'W', 'L', 'w')                                           # middle brace
    for x in range(5, 27, 3): pass
    c.pts('G', (7, 15), (22, 15)); c.pts('v', (9, 15), (10, 14), (24, 15), (20, 15))
    c.r(11, 15, 12, 15, 'V'); c.r(18, 15, 18, 15, 'V')
    c.box(8, 3, 9, 12, 'W', 'L', 'w'); c.box(23, 3, 24, 12, 'W', 'L', 'w')
    c.pts('Y', (15, 7), (16, 8))
    return c

def jobs_board():
    c = Cv(32, 32)
    c.box(3, 8, 5, 31, 'W', 'L', 'w'); c.box(26, 8, 28, 31, 'W', 'L', 'w')       # posts
    c.box(2, 12, 29, 26, 'L', 'h', 'W')                                           # frame
    c.r(5, 15, 26, 23, 'o'); c.r(6, 16, 25, 22, 'C')
    c.r(6, 16, 25, 16, 'c')
    c.box(7, 17, 12, 21, 't', 't', 'C'); c.pts('G', (8, 18), (10, 18), (8, 20), (11, 20)); c.px(9, 17, 'r')
    c.box(14, 17, 18, 20, 'h', 'y', 'Y'); c.pts('G', (15, 18), (17, 18)); c.px(16, 17, 'r')
    c.box(20, 18, 24, 22, 't', 't', 'C'); c.pts('G', (21, 19), (23, 19), (21, 21)); c.px(22, 18, 'b')
    c.box(0, 2, 31, 9, 'r', 'r', 'R'); c.r(1, 4, 30, 4, 'R')                       # little roof
    c.r(1, 3, 30, 3, 'r')
    for x in range(1, 31, 2): c.px(x, 8, 'R')
    c.r(2, 9, 29, 9, 'o'); c.r(1, 2, 30, 2, 'o')
    c.r(1, 2, 30, 2, 'o')
    c.r(3, 29, 5, 31, 'w') if False else None
    c.r(10, 26, 21, 27, 'o'); c.r(11, 26, 20, 26, 'w') if False else None
    return c

def notice_board():
    c = Cv(16, 32)
    c.box(0, 2, 15, 31, 'W', 'L', 'w')                                            # wood frame
    c.r(2, 4, 13, 29, 'o'); c.r(3, 5, 12, 28, 'd')                                 # cork
    c.r(3, 5, 12, 5, 'h')
    for x, y in [(4, 24), (9, 26), (6, 12), (11, 19), (5, 8)]: c.px(x, y, 'w')
    c.box(4, 6, 8, 11, 't', 't', 'C'); c.pts('G', (5, 8), (7, 8), (5, 9)); c.px(6, 7, 'r')
    c.box(9, 8, 12, 14, 'h', 'y', 'Y'); c.pts('G', (10, 10), (11, 11)); c.px(10, 9, 'b')
    c.box(4, 14, 8, 19, 'c', 'c', 'C'); c.pts('G', (5, 16), (7, 16), (6, 17)); c.px(6, 15, 'r')
    c.box(8, 17, 12, 23, 't', 't', 'C'); c.pts('G', (9, 19), (11, 19), (10, 21)); c.px(10, 18, 'v')
    c.box(4, 22, 7, 27, 'h', 'y', 'Y'); c.pts('G', (5, 24), (6, 25)); c.px(5, 23, 'r')
    c.r(1, 0, 14, 1, 'o'); c.r(2, 1, 13, 1, 'L')                                   # top rail
    c.r(0, 2, 0, 31, 'o')
    return c

def rock():
    c = Cv(16, 16)
    rows = ["................",
            ".....oooooo.....",
            "...ooollllggo...",
            "..ollllgggggoo..",
            ".ollllggggggggo.",
            ".olllgggokggggo.",
            "oolllggggokgggGo",
            "ollgggggookggGGo",
            "olgggggggoogGGGo",
            "olggnggggookGGGo",
            "oggggggggggkGGGo",
            "ogggggggggGGGGGo",
            ".oGggggggGGGGGo.",
            ".ooGGGGGGGGGGoo.",
            "..oooGGGGGGooo..",
            "....oooooooo...."]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.': c.px(x, y, ch)
    c.pts('N', (4, 9)); c.pts('n', (4, 10))
    return c

ART = [('prop/stall', stall()), ('town/jeep-stop', jeep_stop()), ('town/blacksmith', blacksmith()),
       ('town/junkshop', junkshop()), ('farm/coop-door', coop_door()), ('farm/pen-gate', pen_gate()),
       ('town/jobs-board', jobs_board()), ('board/notice', notice_board()), ('quarry/rock', rock())]

def main(src, out, preview):
    base = Image.open(src).convert('RGBA')
    meta = json.load(open(src.replace('.png', '.json')))
    y0 = base.height; h = max(a.h for _, a in ART)
    sheet = Image.new('RGBA', (base.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    x0 = 0
    for name, cv in ART:
        for y, row in enumerate(cv.g):
            for x, ch in enumerate(row):
                if ch != '.': sheet.putpixel((x0 + x, y0 + y), C[ch] + (255,))
        meta['sprites'][name] = {'x': x0, 'y': y0, 'w': cv.w, 'h': cv.h}; x0 += cv.w
    meta['image'] = 'our-art-v22.png'
    meta['note'] += (" v22 adds the CTL-873 world props that drew as coloured boxes (market stall, jeep stop, blacksmith's"
                     " forge, junkshop, coop door, pen gate, jobs board, the hall's notice board, the quarry's rock node;"
                     " drawn by docs/design/tools/gen_props.py) in a row under v21 at y 1115; earlier rects are unchanged.")
    sheet.save(f'{out}/our-art-v22.png'); json.dump(meta, open(f'{out}/our-art-v22.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (150, 190, 110, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(preview)

if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2], sys.argv[3])
