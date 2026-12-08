# Draws the fine ring (CTL-904: the proposal's dearer ring, the catalog's fine_ring) in the shape of Item/Engagement ring
# (16 x 16, dark outline) with a gold band (the Gold bar's tones) and a red ruby, and appends it to the our-art sheet as
# a new row under v26 (v27).
# Usage: python3 -I gen_fine_ring.py <our-art-v26.png> <our-art-v26.json> <out-dir>
#   writes <out-dir>/our-art-v27.png and <out-dir>/our-art-v27.json (earlier rects unchanged, a note line added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v26 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'r': (200, 50, 62), 'p': (244, 140, 150), 'g': (242, 193, 78), 'y': (255, 236, 160),
     'd': (196, 140, 40)}

def fix(rows):
    rows = [r.ljust(16, '.')[:16] for r in rows]
    assert len(rows) == 16
    return rows

FINE_RING = fix([  # the engagement ring's shape: a ruby set on top of a gold band
    "", "......oooo", ".....oppro", ".....orrro", "......oooo", ".....oggggo",
    "....ogooooyo", "...ogo....ogo", "...ogo....ogo", "...ogo....ogo", "....ogooooyo", ".....oggggo", "......oooo",
    "", "", ""])

NAME = 'Item/Fine ring'

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA'); y0 = base.height
    sheet = Image.new('RGBA', (base.width, y0 + 16), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    for y, row in enumerate(FINE_RING):
        for x, c in enumerate(row):
            if c != '.': sheet.putpixel((x, y0 + y), C[c] + (255,))
    new = v + 1
    sheet.save(f'{out}/our-art-v{new}.png')
    data = dict(old); data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['note'] = old['note'] + (f' v{new} adds the CTL-904 fine ring (Item/Fine ring: the Engagement ring in gold with a '
                                  f'ruby; drawn by docs/design/tools/gen_fine_ring.py) in a row under v{v} at y {y0}; '
                                  f'earlier rects are unchanged.')
    data['sprites'] = dict(old['sprites']); data['sprites'][NAME] = {'x': 0, 'y': y0, 'w': 16, 'h': 16}
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
