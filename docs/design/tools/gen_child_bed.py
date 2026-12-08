# Draws the child's bed (CTL-915: a single bed for a child, 16 x 32, head at the top) in the pack palette of the
# Pet bed / Crib (baby) art (dark outline, wood frame, cream pillow, blue blanket) and puts it on the our-art sheet
# in free space (a row under v27 at y 1243, so the sheet grows by 32 px) as v28.
# Usage: python3 gen_child_bed.py <our-art-v27.png> <our-art-v27.json> <out-dir>
#   writes <out-dir>/our-art-v28.png and <out-dir>/our-art-v28.json (earlier rects unchanged, a note line added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v27 art).
import json, sys
from PIL import Image

C = {'a': (59, 42, 38), 'b': (150, 100, 60), 'i': (110, 70, 42), 'c': (242, 230, 201), 'h': (255, 248, 235),
     'd': (150, 200, 230), 'g': (110, 150, 210), 'f': (232, 140, 150)}

BED = [  # 16 x 32
    "................",
    "..aaaaaaaaaaaa..",
    ".abbbbbbbbbbbba.",
    ".abbbbbbbbbbbba.",
    ".abiiiiiiiiiiba.",
    ".abaaaaaaaaaaba.",
    ".abachhhhhhcaba.",
    ".abaccccccccaba.",
    ".abachhhhhhcaba.",
    ".abaccccccccaba.",
    ".abaaaaaaaaaaba.",
    ".abaddddddddaba.",
    ".abaddddddddaba.",
    ".abadffddddgaba.",
    ".abadffddddgaba.",
    ".abaddddddddaba.",
    ".abaggggggggaba.",
    ".abaddddddddaba.",
    ".abaddddddddaba.",
    ".abaddddfddgaba.",
    ".abaddddddddaba.",
    ".abaddddddddaba.",
    ".abaggggggggaba.",
    ".abaddddddddaba.",
    ".abaddddddddaba.",
    ".abaaaaaaaaaaba.",
    ".abbbbbbbbbbbba.",
    ".abiiiiiiiiiiba.",
    ".aaaaaaaaaaaaaa.",
    "..aa........aa..",
    "................",
    "................",
]
BED = [r.ljust(16, '.')[:16] for r in BED]
assert len(BED) == 32

NAME = 'Furniture/Child bed'

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA'); y0 = base.height
    sheet = Image.new('RGBA', (base.width, y0 + 32), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    for y, row in enumerate(BED):
        for x, c in enumerate(row):
            if c != '.': sheet.putpixel((x, y0 + y), C[c] + (255,))
    new = v + 1
    sheet.save(f'{out}/our-art-v{new}.png')
    data = dict(old); data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['note'] = old['note'] + (f' v{new} (CTL-915): Furniture/Child bed, 16 x 32 (a single child\'s bed, head at the top; '
                                  f'drawn by docs/design/tools/gen_child_bed.py) in a row under v{v} at y {y0}; '
                                  f'earlier rects are unchanged.')
    data['sprites'] = dict(old['sprites']); data['sprites'][NAME] = {'x': 0, 'y': y0, 'w': 16, 'h': 32}
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
