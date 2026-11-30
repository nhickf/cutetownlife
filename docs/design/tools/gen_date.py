# Draws the dating art the packs don't have (our own art, pack palette, dark outline like the items) and appends it to
# the our-art sheet as a new row under v14. D-1302 (v15): the friendship bracelet (woven beads, the gift that asks
# someone out at 8 hearts) and a heart icon (16 x 16; hearts, heart events and the couple badge).
# Usage: python3 -I gen_date.py <our-art-v14.png> <out-dir>
#   writes <out-dir>/our-art-v15.png, <out-dir>/date-v15.json (the new rects) and date-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v14 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'r': (200, 72, 60), 'R': (150, 48, 44), 'p': (232, 140, 150), 'y': (242, 193, 78),
     'b': (110, 150, 210), 'g': (110, 160, 80), 'c': (242, 230, 201), 'w': (255, 248, 235)}

def fix(rows, w):
    return [r.ljust(w, '.')[:w] for r in rows]

BRACELET = fix([
    "................",
    ".....oooooo.....",
    "...oo.yrbgy.oo..",
    "..or........ro..",
    ".ob..........bo.",
    ".og..........go.",
    "oy............yo",
    "or............ro",
    "ob............bo",
    "oy............yo",
    ".og..........go.",
    ".or..........ro.",
    "..ob........bo..",
    "...oo.ygrby.oo..",
    ".....oooooo.....",
    "................"], 16)

HEART = fix([
    "................",
    "................",
    "...ooo....ooo...",
    "..orrro..orrro..",
    ".orwprroorrrrro.",
    ".orpprrrrrrrrro.",
    ".orrrrrrrrrrrro.",
    ".orrrrrrrrrrRro.",
    "..orrrrrrrrRro..",
    "...orrrrrrRro...",
    "....orrrrRro....",
    ".....orrRro.....",
    "......orro......",
    ".......oo.......",
    "................",
    "................"], 16)

ART = [('Item/Friendship bracelet', BRACELET), ('Icon/Heart', HEART)]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v14 = Image.open(src).convert('RGBA'); y0 = v14.height; h = 16
    sheet = Image.new('RGBA', (v14.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v14, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        w = len(g[0]); assert all(len(r) == w for r in g), name
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': w, 'h': len(g)}; x0 += w
    sheet.save(f'{out}/our-art-v15.png'); json.dump(rects, open(f'{out}/date-v15.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (201, 180, 138, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/date-preview.png')
