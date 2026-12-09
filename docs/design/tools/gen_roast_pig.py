# Draws the CTL-931 whole roast pig in gen_pantry_art.py's style (the dishes' palette, dark outline, 16 x 16):
# Dish/Whole roast pig, a golden lechon lying on a banana leaf with an apple in its mouth. Appends it to the our-art
# sheet as a new row under v31 (v32) at x 0.
# Usage: python3 -I gen_roast_pig.py <our-art-v31.png> <our-art-v31.json> <out-dir>
#   writes <out-dir>/our-art-v32.png and <out-dir>/our-art-v32.json (earlier rects unchanged, a note sentence added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v31 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'k': (230, 150, 70), 'y': (240, 224, 168), 'n': (176, 120, 72), 'N': (122, 74, 42),
     'd': (92, 52, 34), 'r': (196, 56, 52), 'g': (110, 160, 80), 'G': (76, 122, 62)}

WHOLE_ROAST_PIG = [  # head to the left, an apple (r) in its mouth, crisp golden skin, legs tucked, on a banana leaf
    "................",
    "................",
    "................",
    "...oo...oooooo..",
    "..oNo.ooyyyykkoo",
    "..oNnokkkkkkkkno",
    ".onkknkkkkkkkkko",
    ".okdkkkkkkkkkkno",
    "onnkkkkkkkkkkkNo",
    "orronkkkkkkkkNNo",
    "orro.oonnnnnNNo.",
    ".oo.oNo.....oNo.",
    ".ogggoggggggogGo",
    "ogggggggggggggGo",
    ".oGGGGGGGGGGGGo.",
    "..oooooooooooo..",
]
assert len(WHOLE_ROAST_PIG) == 16 and all(len(r) == 16 for r in WHOLE_ROAST_PIG)

PIECES = [('Dish/Whole roast pig', WHOLE_ROAST_PIG)]

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA'); y0 = base.height
    sheet = Image.new('RGBA', (base.width, y0 + 16), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    for i, (name, rows) in enumerate(PIECES):
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((i * 16 + x, y0 + y), C[c] + (255,))
    new = v + 1
    sheet.save(f'{out}/our-art-v{new}.png')
    data = dict(old); data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['note'] = old['note'] + (f' v{new} adds the CTL-931 whole roast pig (Dish/Whole roast pig, 16 x 16: a golden '
                                  f'lechon with an apple on a banana leaf; drawn by docs/design/tools/gen_roast_pig.py) '
                                  f'in a row under v{v} at y {y0}; earlier rects are unchanged.')
    data['sprites'] = dict(old['sprites'])
    for i, (name, _) in enumerate(PIECES): data['sprites'][name] = {'x': i * 16, 'y': y0, 'w': 16, 'h': 16}
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
