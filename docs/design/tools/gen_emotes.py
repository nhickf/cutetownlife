# Draws the D-1004 chat art (our own art, pack palette, dark outline like the item icons) and appends it to the
# our-art sheet as a new row under v5: four emotes (wave, laugh, thumbs up, come here) and the HUD chat button icon.
# The heart emote is the existing Icon/Heart.
# Usage: python3 -I gen_emotes.py <our-art-v5.png> <out-dir>
# CTL-863 (v21): python3 -I gen_emotes.py v21 <our-art-v20.png> <out-dir>  (see add_v21 below)
#   writes <out-dir>/our-art-v6.png, <out-dir>/emotes-v6.json (the new rects) and emotes-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v5 art).
import json, sys
from PIL import Image

O = (59, 42, 38)
C = {'o': O, 's': (240, 196, 150), 'S': (204, 150, 108), 'y': (242, 193, 78), 'Y': (196, 140, 50),
     'c': (242, 230, 201), 'C': (201, 180, 138), 'r': (200, 72, 60), 'b': (90, 155, 224), 'B': (56, 104, 168)}

def grid(rows):
    g = [['.'] * 16 for _ in range(16)]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.': g[y][x] = ch
    return g

WAVE = grid([  # an open hand with motion lines
    "................",
    "..o....oo.......",
    ".o....osso.oo...",
    "o..oo.osso.osso.",
    "..osso.osso.osso",
    "..osso.osso.osso",
    "...osso.ossoosso",
    "...ossooossoosso",
    "....osssssssssso",
    "...ooosssssssso.",
    "..ossoosssssso..",
    "..osssssssssso..",
    "...osssssssSo...",
    "....ossssSSo....",
    ".....oooooo.....",
    "................"])

LAUGH = grid([  # a round face, eyes shut, open mouth
    "................",
    ".....oooooo.....",
    "...ooyyyyyyoo...",
    "..oyyyyyyyyyyo..",
    ".oyyyyyyyyyyyyo.",
    ".oyoyyoyyoyyoyo.",
    "oyyyooyyyyooyyyo",
    "oyyyyyyyyyyyyyyo",
    "oyyooooooooooyyo",
    "oyyorrrrrrrroyyo",
    ".oyyorrrrrroyyo.",
    ".oyyyoorrooyyyo.",
    "..oyyyyooyyyyo..",
    "...ooYYYYYYoo...",
    ".....oooooo.....",
    "................"])

THUMB = grid([  # thumbs up
    "................",
    ".......oo.......",
    "......osso......",
    "......osso......",
    ".....ossso......",
    ".....osso.......",
    "oooooossoooooo..",
    "obbboossssssso..",
    "obbbossoooooso..",
    "obbbosssssssso..",
    "obbbossoooooo...",
    "obbbosssssssso..",
    "obbbossoooooo...",
    "oBBBossssssso...",
    "oooooooooooo....",
    "................"])

COME = grid([  # come here: an arrow pointing back toward a palm-up hand with a curled finger
    "................",
    "....oo..........",
    "...obo..........",
    "..obbooooooooo..",
    ".obbbbbbbbbbbbo.",
    "..obbooooooooo..",
    "...obo..........",
    "....oo....ooo...",
    "..........osso..",
    "...oooooooosso..",
    "..ossssssssoso..",
    ".osssssssssso...",
    ".osssssssssso...",
    "..oSssssssSo....",
    "...oooooooo.....",
    "................"])

CHAT = grid([  # a speech bubble with three dots
    "................",
    "................",
    "..oooooooooooo..",
    ".occcccccccccco.",
    "occcccccccccccco",
    "occcccccccccccco",
    "occooccooccoocco",
    "occooccooccoocco",
    "occcccccccccccco",
    "oCcccccccccccCco",
    ".oCCCCCCCCCCCCo.",
    "..oooooCCoooooo.",
    "......oCo.......",
    "......oo........",
    "................",
    "................"])

ART = [('Emote/Wave', WAVE), ('Emote/Laugh', LAUGH), ('Emote/Thumbs up', THUMB), ('Emote/Come here', COME),
       ('Icon/Chat', CHAT)]

def bubble(marks):  # Icon/Chat's bubble, its three dots cleared, then marks = {(x, y): colour char}
    g = [list(r) for r in CHAT]
    for y in range(3, 10):
        for x in range(1, 15):
            if g[y][x] == 'o': g[y][x] = 'c'
    for (x, y), ch in marks.items(): g[y][x] = ch
    return g

def face(mouth):
    m = {(5, 5): 'o', (5, 6): 'o', (10, 5): 'o', (10, 6): 'o'}
    m.update({p: 'o' for p in mouth})
    return bubble(m)

HEART = ['.rr.rr.', 'rrrrrrr', 'rrrrrrr', '.rrrrr.', '..rrr..', '...r...']
LOVE = bubble({(5 + x, 4 + y): ch for y, row in enumerate(HEART) for x, ch in enumerate(row) if ch != '.'})
SMILE = face([(5, 8), (10, 8), (6, 9), (7, 9), (8, 9), (9, 9)])
FLAT = face([(x, 8) for x in range(5, 11)])
FROWN = face([(6, 8), (7, 8), (8, 8), (9, 8), (5, 9), (10, 9)])

def contest_table():  # 32 x 24: a table under a blue cloth with a cream trim, a red rosette with tails, wooden legs
    g = [['.'] * 32 for _ in range(24)]
    def rect(x0, y0, x1, y1, ch):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1): g[y][x] = ch
    rect(3, 3, 28, 8, 'o'); rect(4, 4, 27, 7, 'c'); rect(4, 8, 27, 8, 'C')   # the table top
    rect(1, 9, 30, 21, 'o'); rect(2, 10, 29, 20, 'b'); rect(2, 19, 29, 20, 'B')  # the cloth hanging down
    rect(2, 10, 29, 10, 'c'); rect(2, 11, 29, 11, 'C')                          # cream trim along the top edge
    for x in range(2, 30, 3): g[21][x] = 'o'                                    # a scalloped hem
    rect(5, 22, 6, 23, 'Y'); rect(25, 22, 26, 23, 'Y')                          # legs
    rect(14, 13, 17, 16, 'o'); rect(15, 14, 16, 15, 'y')                        # the rosette's middle
    for (x, y) in [(12, 13), (13, 13), (12, 14), (13, 14), (18, 13), (19, 13), (18, 14), (19, 14),
                   (12, 15), (13, 15), (18, 15), (19, 15)]: g[y][x] = 'r'
    for (x, y) in [(14, 17), (15, 17), (14, 18), (13, 18), (16, 17), (17, 17), (17, 18), (18, 18)]: g[y][x] = 'r'
    for (x, y) in [(14, 12), (15, 12), (16, 12), (17, 12)]: g[y][x] = 'r'
    return g

def add_v21(src, out):  # our-art-v20.png -> our-art-v21.png + our-art-v21.json (v20's rects unchanged + the new)
    import os
    base = Image.open(src).convert('RGBA'); y0 = base.height
    meta = json.load(open(src.replace('.png', '.json')))
    y0 = max(r['y'] + r['h'] for r in meta['sprites'].values()); h = 24
    sheet = Image.new('RGBA', (base.width, max(base.height, y0 + h)), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    art = [('Emote/Love', LOVE), ('Emote/Smile', SMILE), ('Emote/Flat', FLAT), ('Emote/Frown', FROWN),
           ('Prop/Contest table', contest_table())]
    x0 = 0
    for name, g in art:
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        meta['sprites'][name] = {'x': x0, 'y': y0, 'w': len(g[0]), 'h': len(g)}; x0 += len(g[0])
    meta['image'] = 'our-art-v21.png'
    meta['note'] += (f" v21 adds the CTL-863 gift reaction emotes (love, smile, flat, frown: 16 x 16 speech bubbles) and the"
                     f" CTL-868 contest table (32 x 24; drawn by docs/design/tools/gen_emotes.py) in a row under v20 at y {y0};"
                     " earlier rects are unchanged.")
    sheet.save(f'{out}/our-art-v21.png'); json.dump(meta, open(f'{out}/our-art-v21.json', 'w'), indent=1)

if __name__ == '__main__' and sys.argv[1] == 'v21':
    add_v21(sys.argv[2], sys.argv[3]); sys.exit(0)

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v5 = Image.open(src).convert('RGBA'); y0 = v5.height; h = 16
    sheet = Image.new('RGBA', (v5.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v5, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': 16, 'h': 16}; x0 += 16
    sheet.save(f'{out}/our-art-v6.png'); json.dump(rects, open(f'{out}/emotes-v6.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (200, 170, 120, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/emotes-preview.png')
