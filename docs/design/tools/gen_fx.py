# Draws the D-602 tool and farm effects (our own art, pack palette) and appends them to the our-art sheet.
# Usage: python3 -I gen_fx.py <our-art-v1.png> <out-dir>
#   writes <out-dir>/our-art-v2.png (v1 + a new row of effects) and <out-dir>/fx-v2.json (the new rects)
# The art is generated in code (counts as AI-made for the store AI-content question, like the v1 weather FX).
import json, math, sys
from PIL import Image

SRC, OUT = sys.argv[1], sys.argv[2]
C = {  # pack-palette colours
    'D': (122, 82, 54), 'd': (168, 121, 77), 'l': (201, 162, 122),          # dirt
    'G': (63, 110, 59), 'g': (127, 178, 74), 'Y': (242, 193, 78), 'W': (242, 230, 201),
    'K': (90, 58, 34), 'k': (176, 140, 80),                                   # seed, grain
    'B': (122, 74, 42), 'b': (176, 115, 66),                                  # wood chips
    'S': (107, 107, 115), 's': (167, 167, 173),                               # stone chips
}

def frame(w, h): return Image.new('RGBA', (w, h), (0, 0, 0, 0))
def px(im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height: im.putpixel((int(x), int(y)), C[c] + (255,))

def dust():  # till: a puff of soil from the hoe, 4 frames 16 x 8 (2 x 2 clumps that spread, shrink and thin out)
    out = []
    for f, (r, n, size) in enumerate([(1.5, 3, 2), (3, 5, 2), (4.5, 5, 1), (6, 3, 1)]):
        im = frame(16, 8)
        for i in range(n):
            a = math.pi * (0.15 + 0.7 * i / max(1, n - 1)); x = 7 + math.cos(a) * r * 1.3; y = 6 - math.sin(a) * r * 0.9
            for dx in range(size):
                for dy in range(size): px(im, x + dx, y + dy, 'l' if dy == 0 else 'd')
            if size == 2: px(im, x + 1, y + 2, 'D')
        out.append(im)
    return out

def seed():  # plant: a seed drops and the soil closes over it, 3 frames 8 x 8
    out = []
    for f in range(3):
        im = frame(8, 8)
        if f == 0: px(im, 4, 2, 'K'); px(im, 4, 3, 'K')
        if f == 1: px(im, 4, 5, 'K'); px(im, 3, 6, 'd'); px(im, 5, 6, 'd')
        if f == 2:
            for x in range(2, 7): px(im, x, 7, 'd')
            for x in range(3, 6): px(im, x, 6, 'l')
        out.append(im)
    return out

def pop():  # harvest: leaf bits and a glint burst from the plant, 4 frames 16 x 16
    out = []
    for f, r in enumerate([2, 4, 6, 7]):
        im = frame(16, 16)
        for i in range(6):
            a = 2 * math.pi * i / 6 + 0.3; x = 8 + math.cos(a) * r; y = 8 + math.sin(a) * r - f * 0.5
            if f == 3 and i % 2: continue
            c = 'g' if i % 2 else 'G'
            px(im, x, y, c)
            if f < 2: px(im, x + 1, y, c)
        if f < 3:  # glint in the middle
            s = [1, 2, 1][f]; px(im, 8, 8, 'W')
            for k in range(1, s + 1): px(im, 8 - k, 8, 'Y'); px(im, 8 + k, 8, 'Y'); px(im, 8, 8 - k, 'Y'); px(im, 8, 8 + k, 'Y')
        out.append(im)
    return out

def grain():  # feed: grain scattered on the ground, 3 frames 16 x 8
    out = []
    pts = [(-5, 0.9), (-3, 1.2), (-1, 1.0), (1, 1.3), (3, 1.1), (5, 0.8)]
    for f in range(3):
        im = frame(16, 8)
        for i, (vx, vy) in enumerate(pts):
            t = (f + 1) / 3; x = 8 + vx * t; y = 1 + 6 * t * vy if f < 2 else 7
            px(im, x, min(7, y), 'k' if i % 2 else 'Y')
        out.append(im)
    return out

def sparkle():  # collect (egg, milk): a four-point twinkle, 4 frames 8 x 8
    out = []
    for f, s in enumerate([1, 2, 3, 1]):
        im = frame(8, 8); px(im, 4, 4, 'W')
        for k in range(1, s + 1):
            c = 'Y' if k > 1 else 'W'
            px(im, 4 - k, 4, c); px(im, 4 + k, 4, c); px(im, 4, 4 - k, c); px(im, 4, 4 + k, c)
        out.append(im)
    return out

def chips(dark, light):  # chop and break: chips fly up and fall, 3 frames 16 x 16
    out = []
    vel = [(-3, -4), (-1, -5), (2, -4.5), (4, -3)]
    for f in range(3):
        im = frame(16, 16); t = f + 1
        for i, (vx, vy) in enumerate(vel):
            x = 8 + vx * t * 0.8; y = 11 + vy * t * 0.8 + 1.2 * t * t
            c = dark if i % 2 else light
            px(im, x, y, c); px(im, x + 1, y, c)
            if f == 0: px(im, x, y + 1, dark)
        out.append(im)
    return out

FX = [  # name, frames, frameMs, timed to (Cozy People animation, frame index where it starts)
    ('FX/Dust', dust(), 100, 'HOE frame 3 (the blade hits the soil)'),
    ('FX/Seed', seed(), 120, 'PICK UP frame 2 (the hand lowers)'),
    ('FX/Pop', pop(), 90, 'PICK UP frame 3 (the crop comes up)'),
    ('FX/Grain', grain(), 120, 'PICK UP frame 2'),
    ('FX/Sparkle', sparkle(), 100, 'PICK UP frame 4 (item in hand)'),
    ('FX/Chips wood', chips('B', 'b'), 80, 'AXE frame 4 (the 60 ms hit frame)'),
    ('FX/Chips stone', chips('S', 's'), 80, 'PICKAXE frame 4 (the 60 ms hit frame)'),
]

if __name__ == '__main__':
    v1 = Image.open(SRC).convert('RGBA')
    row_y = v1.height  # new row under v1
    width = max(v1.width, sum(len(fr) * fr[0].width for _, fr, _, _ in FX))
    height = row_y + max(fr[0].height for _, fr, _, _ in FX)
    sheet = Image.new('RGBA', (width, height), (0, 0, 0, 0)); sheet.alpha_composite(v1, (0, 0))
    rects, x = {}, 0
    for name, frames, ms, cue in FX:
        w, h = frames[0].size
        for i, im in enumerate(frames): sheet.alpha_composite(im, (x + i * w, row_y))
        rects[name] = {'x': x, 'y': row_y, 'w': w * len(frames), 'h': h, 'frames': len(frames), 'frameMs': ms, 'cue': cue}
        x += w * len(frames)
    sheet.save(f'{OUT}/our-art-v2.png')
    json.dump(rects, open(f'{OUT}/fx-v2.json', 'w'), indent=1)
    big = sheet.crop((0, row_y, x, height)); big.resize((big.width * 6, big.height * 6), Image.NEAREST).save(f'{OUT}/fx-preview.png')
