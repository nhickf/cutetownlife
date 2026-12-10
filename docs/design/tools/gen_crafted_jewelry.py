# Draws the CTL-970 crafted jewelry in gen_fine_ring.py's / gen_jeweler_art.py's style (pack palette, dark outline, 1x
# pixels, 16 x 16): Item/Silver necklace (a silver chain loop with a small pendant), Item/Jade charm (a green jade
# teardrop on a silver chain) and Item/Ruby ring (the Fine ring's band shape in gold with a bigger ruby). Item/Copper ring
# exists since v11. Appends them to the our-art sheet as a new row under v34 (v35), side by side from x 0.
# Usage: python3 -I gen_crafted_jewelry.py <our-art-v34.png> <our-art-v34.json> <out-dir>
#   writes <out-dir>/our-art-v35.png and <out-dir>/our-art-v35.json (earlier rects unchanged, a note sentence added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v34 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (236, 240, 244), 'l': (196, 204, 212), 'd': (140, 150, 160),  # silver bar's tones
     'j': (88, 184, 120), 'J': (50, 130, 84), 'h': (170, 235, 190),  # jade
     'r': (200, 50, 62), 'R': (140, 30, 50), 'p': (244, 140, 150),  # ruby (Item/Ruby, Item/Fine ring)
     'g': (242, 193, 78), 'y': (255, 236, 160)}

def fix(rows):
    rows = [r.ljust(16, '.')[:16] for r in rows]
    assert len(rows) == 16
    return rows

CHAIN = [  # a chain hanging in a V that ends at the pendant's bale (rows 0 to 7)
    "",
    "..d..........d..",
    "..ld........dl..",
    "...ld......dl...",
    "...ld......dl...",
    "....ld....dl....",
    ".....ld..dl.....",
    "......lddl......"]

SILVER_NECKLACE = fix(CHAIN + [
    ".......oo.......",
    "......owlo......",
    ".....owwldo.....",
    ".....owwldo.....",
    "......owdo......",
    ".......oo.......", "", ""])

JADE_CHARM = fix(CHAIN + [
    ".......oo.......",
    "......ohjo......",
    ".....ohjjJo.....",
    ".....ohjjJo.....",
    ".....ojjjJo.....",
    "......ojJo......",
    ".......oo.......", ""])

RUBY_RING = fix([  # the fine ring's band, lower, under a bigger ruby
    "", "......oooo......", ".....opprro.....", "....opprrrRo....", "....orrrrrRo....", ".....orrrRo.....",
    "......oRRo......", ".....oggggo.....", "....ogooooyo....", "...ogo....ogo...", "...ogo....ogo...",
    "...ogo....ogo...", "....ogooooyo....", ".....oggggo.....", "......oooo......", ""])

SPRITES = [('Item/Silver necklace', SILVER_NECKLACE), ('Item/Jade charm', JADE_CHARM), ('Item/Ruby ring', RUBY_RING)]

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA'); y0 = base.height
    sheet = Image.new('RGBA', (base.width, y0 + 16), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    new = v + 1
    data = dict(old); data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['sprites'] = dict(old['sprites'])
    x = 0
    for name, rows in SPRITES:
        for y, row in enumerate(rows):
            for xx, c in enumerate(row):
                if c != '.': sheet.putpixel((x + xx, y0 + y), C[c] + (255,))
        data['sprites'][name] = {'x': x, 'y': y0, 'w': 16, 'h': 16}
        x += 16
    assert x <= base.width
    sheet.save(f'{out}/our-art-v{new}.png')
    data['note'] = old['note'] + (f' v{new} adds the CTL-970 crafted jewelry (Item/Silver necklace, Item/Jade charm, '
                                  f'Item/Ruby ring, 16 x 16; drawn by docs/design/tools/gen_crafted_jewelry.py) in a row '
                                  f'under v{v} at y {y0}; earlier rects are unchanged.')
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
