# Draws the CTL-966 fire extinguisher in gen_roast_pig.py's style (dark outline, 16 x 16): Upgrade/Extinguisher, a
# red canister with a black hose, a grey valve and a white label band. Appends it to the our-art sheet as a new row
# under v33 (v34) at x 0.
# Usage: python3 -I gen_extinguisher.py <our-art-v33.png> <our-art-v33.json> <out-dir>
#   writes <out-dir>/our-art-v34.png and <out-dir>/our-art-v34.json (earlier rects unchanged, a note sentence added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v33 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'r': (196, 56, 52), 'R': (150, 38, 40), 'h': (232, 112, 96), 's': (168, 168, 176),
     'S': (112, 112, 124), 'w': (240, 236, 224), 'k': (40, 34, 34)}

EXTINGUISHER = [  # the valve and handle at the top, the hose curling down the left side, a white label band
    "......oooo......",
    ".....osssSo.....",
    "...ooosSSoooo...",
    "..okkoossoSSo...",
    ".okooorrrro.....",
    ".ok.orhrrrRo....",
    ".ok.ohrrrrRo....",
    ".ok.ohrrrrRo....",
    ".ok.owwwwwwo....",
    ".ok.owwwwwwo....",
    ".ok.ohrrrrRo....",
    "..o.ohrrrrRo....",
    "....ohrrrrRo....",
    "....orrrrRRo....",
    "....oRRRRRRo....",
    ".....oooooo.....",
]
assert len(EXTINGUISHER) == 16 and all(len(r) == 16 for r in EXTINGUISHER)

PIECES = [('Upgrade/Extinguisher', EXTINGUISHER)]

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
    data['note'] = old['note'] + (f' v{new} adds the CTL-966 fire extinguisher (Upgrade/Extinguisher, 16 x 16: a red '
                                  f'canister with a black hose and a white label; drawn by '
                                  f'docs/design/tools/gen_extinguisher.py) in a row under v{v} at y {y0}; earlier '
                                  f'rects are unchanged.')
    data['sprites'] = dict(old['sprites'])
    for i, (name, _) in enumerate(PIECES): data['sprites'][name] = {'x': i * 16, 'y': y0, 'w': 16, 'h': 16}
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
