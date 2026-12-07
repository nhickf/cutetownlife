# Draws the braised pork dish (CTL-887: cooking's fifth recipe, the catalog's braised_pork) in gen_food.py's style
# (pack palette, dark outline, 16 x 16) and appends it to the our-art sheet as a new row under v23 (v24).
# Usage: python3 -I gen_braised_pork.py <our-art-v23.png> <our-art-v23.json> <out-dir>
#   writes <out-dir>/our-art-v24.png and <out-dir>/our-art-v24.json (earlier rects unchanged, a note line added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v23 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (242, 242, 236), 'W': (210, 210, 200), 'n': (176, 120, 72), 'N': (122, 74, 42),
     'd': (92, 52, 34), 'k': (230, 150, 70), 'g': (110, 160, 80), 'p': (240, 170, 190), 'e': (210, 120, 90)}

def fix(rows):
    rows = [r.ljust(16, '.')[:16] for r in rows]
    assert len(rows) == 16
    return rows

BRAISED_PORK = fix([  # a bowl of dark braised pork cubes with carrot and a green onion leaf, steam above
    "", "....o..o..o", "...o..o..o", "", "..oooooooooooo", ".onNdkNndNkNdno", ".oNdnNdgNnkdNNo",
    "..owwwwwwwwwwo", "..owWWWWWWWWwo", "...owWWWWWWwo", "....owwwwwwo", ".....oooooo", "", "", "", ""])

NAME = 'Dish/Braised pork'

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA'); y0 = base.height
    sheet = Image.new('RGBA', (base.width, y0 + 16), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    for y, row in enumerate(BRAISED_PORK):
        for x, c in enumerate(row):
            if c != '.': sheet.putpixel((x, y0 + y), C[c] + (255,))
    new = v + 1
    sheet.save(f'{out}/our-art-v{new}.png')
    data = dict(old); data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['note'] = old['note'] + (f' v{new} adds the CTL-887 braised pork dish (Dish/Braised pork, drawn by '
                                  f'docs/design/tools/gen_braised_pork.py) in a row under v{v} at y {y0}; earlier rects '
                                  f'are unchanged.')
    data['sprites'] = dict(old['sprites']); data['sprites'][NAME] = {'x': 0, 'y': y0, 'w': 16, 'h': 16}
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
