# Draws the D-1004 chat art (our own art, pack palette, dark outline like the item icons) and appends it to the
# our-art sheet as a new row under v5: four emotes (wave, laugh, thumbs up, come here) and the HUD chat button icon.
# The heart emote is the existing Icon/Heart.
# Usage: python3 -I gen_emotes.py <our-art-v5.png> <out-dir>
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
