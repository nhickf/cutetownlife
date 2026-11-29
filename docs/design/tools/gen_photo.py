# Draws the framed photos the packs don't have (our own art, pack palette, dark outline like the furniture) and
# appends them to the our-art sheet as a new row under v12. D-1204 (v13): a small framed photo (16 x 16) and a large
# one (32 x 24), both hung on a wall; the picture inside is a tiny farm scene (sky, field, a figure). In the game the
# frame is drawn around the player's own photo; these sprites are the frames' look in the furniture box and the icon.
# Usage: python3 -I gen_photo.py <our-art-v12.png> <out-dir>
#   writes <out-dir>/our-art-v13.png, <out-dir>/photo-v13.json (the new rects) and photo-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v12 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (122, 74, 42), 'l': (176, 120, 72), 'y': (242, 193, 78), 'b': (150, 200, 230),
     'g': (110, 160, 80), 'G': (80, 120, 60), 'd': (150, 100, 60), 'c': (242, 230, 201), 'r': (200, 72, 60)}

def fix(rows, w):
    return [r.ljust(w, '.')[:w] for r in rows]

SMALL = fix([
    "................",
    "......oo........",
    ".....o..o.......",
    "..oooooooooooo..",
    "..olllllllllwo..",
    "..olbbbbbbbbwo..",
    "..olbbbbybbbwo..",
    "..olbbbbbbbbwo..",
    "..olggggggggwo..",
    "..olgggrggggwo..",
    "..olddddodddwo..",
    "..olddddddddwo..",
    "..owwwwwwwwwwo..",
    "..oooooooooooo..",
    "................",
    "................"], 16)

LARGE = fix([
    "..............oo................",
    ".............o..o...............",
    "..oooooooooooooooooooooooooooo..",
    "..ollllllllllllllllllllllllllo..",
    "..olccccccccccccccccccccccccwo..",
    "..olcbbbbbbbbbbbbbbbbbbbbbbcwo..",
    "..olcbbbbbbbbbbbbbbbbyybbbbcwo..",
    "..olcbbbbbbbbbbbbbbbbyybbbbcwo..",
    "..olcbbbbbbbbbbbbbbbbbbbbbbcwo..",
    "..olcggggggggggggggggggggggcwo..",
    "..olcgggGgggggggggggGggggggcwo..",
    "..olcggggggggrggggggggggGggcwo..",
    "..olcggggggggrgggggggggggggcwo..",
    "..olcdddddddoodddddddddddddcwo..",
    "..olcdddddddddddddGddddddddcwo..",
    "..olcddGddddddddddddddddGddcwo..",
    "..olcddddddddddddddddddddddcwo..",
    "..olccccccccccccccccccccccccwo..",
    "..owwwwwwwwwwwwwwwwwwwwwwwwwwo..",
    "..oooooooooooooooooooooooooooo..",
    "................................",
    "................................",
    "................................",
    "................................"], 32)

ART = [('Furniture/Photo frame (small)', SMALL), ('Furniture/Photo frame (large)', LARGE)]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v12 = Image.open(src).convert('RGBA'); y0 = v12.height; h = 24
    sheet = Image.new('RGBA', (v12.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v12, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        w = len(g[0]); assert all(len(r) == w for r in g), name
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': w, 'h': len(g)}; x0 += w
    sheet.save(f'{out}/our-art-v13.png'); json.dump(rects, open(f'{out}/photo-v13.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (201, 180, 138, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/photo-preview.png')
