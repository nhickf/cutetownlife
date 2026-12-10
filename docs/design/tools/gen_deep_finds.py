# Draws the CTL-963 deep cave finds in gen_roast_pig.py's style (dark outline, 1x pixels, 16 x 16):
# Mined/Gold ore, Mined/Jade, Mined/Shell fossil, Mined/Fern fossil, and Cave/Deep rock (the quarry rock node
# from the sheet, tinted darker and cooler, for floors 21+). New row under the last one (v33) at x 0.
# Usage: python3 -I gen_deep_finds.py <our-art-v32.png> <our-art-v32.json> <out-dir>
#   writes <out-dir>/our-art-v33.png and <out-dir>/our-art-v33.json (earlier rects unchanged, a note sentence added)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v32 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'b': (150, 132, 118), 'B': (110, 94, 84), 'y': (232, 190, 64), 'Y': (252, 236, 130),
     'g': (86, 176, 120), 'G': (52, 128, 92), 'h': (170, 224, 168), 'e': (74, 52, 46), 'l': (196, 184, 160),
     'L': (160, 148, 124), 'f': (104, 96, 58), 'F': (78, 74, 48)}

GOLD_ORE = [
    "................",
    "................",
    ".....oooooo.....",
    "...ooBbbbbboo...",
    "..oBbbbbbbbbbo..",
    ".oBbbyybbbbbbbo.",
    ".obbyYybbbbyybo.",
    ".obbbyybbbyYybo.",
    ".oBbbbbbbbbyybo.",
    ".obbbbyybbbbbBo.",
    ".obbbyYybbbbbBo.",
    ".oBbbbyybbbBBo..",
    "..oBBbbbbBBoo...",
    "..ooBBBBBBoo....",
    "....oooooooo....",
    "................",
]
JADE = [
    "................",
    "................",
    "....oooooooo....",
    "..ooghhggggGoo..",
    ".oghhhgggggggGo.",
    ".oghhgggggggggo.",
    "oggggggggggggGGo",
    "oggggggggggggGGo",
    "oggggggggggGGGGo",
    "oggggggggGGGGGGo",
    ".ogggggGGGGGGGo.",
    ".oGgggGGGGGGGGo.",
    "..ooGGGGGGGGoo..",
    "....oooooooo....",
    "................",
    "................",
]
SHELL = [
    "................",
    "................",
    "..oooooooooooo..",
    ".olllllllllllLo.",
    "olllloooooollLLo",
    "ollloLLLLLLolLLo",
    "olllLolllloLllLo",
    "ollLollooLoLllLo",
    "ollLolLooLoLllLo",
    "ollLolllllolllLo",
    "ollllLoooLLllLLo",
    "olllllLLLlllLLLo",
    ".olllllllllLLLo.",
    "..oLLLLLLLLLLo..",
    "...oooooooooo...",
    "................",
]
FERN = [
    "................",
    "................",
    "..oooooooooooo..",
    ".olllllllllllLo.",
    "olllllllfllllLLo",
    "ollllllffFllllLo",
    "olllfllfFfllllLo",
    "ollffFlfFfllflLo",
    "olllfFfFFfllfLLo",
    "ollllffFfffFlLLo",
    "olllllfFFfllllLo",
    "olllllllFllllLLo",
    ".ollllllFlllLLo.",
    "..oLLLLLLLLLLo..",
    "...oooooooooo...",
    "................",
]
for g in (GOLD_ORE, JADE, SHELL, FERN):
    assert len(g) == 16 and all(len(r) == 16 for r in g), [len(r) for r in g]

NAMES = ['Mined/Gold ore', 'Mined/Jade', 'Mined/Shell fossil', 'Mined/Fern fossil']
GRIDS = [GOLD_ORE, JADE, SHELL, FERN]

if __name__ == '__main__':
    src_png, src_json, out = sys.argv[1], sys.argv[2], sys.argv[3]
    old = json.load(open(src_json))
    v = old['version']
    base = Image.open(src_png).convert('RGBA'); y0 = base.height
    sheet = Image.new('RGBA', (base.width, y0 + 16), (0, 0, 0, 0)); sheet.alpha_composite(base, (0, 0))
    for i, rows in enumerate(GRIDS):
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((i * 16 + x, y0 + y), C[c] + (255,))
    r = old['sprites']['quarry/rock']
    for y in range(r['h']):
        for x in range(r['w']):
            R, G, B, A = base.getpixel((r['x'] + x, r['y'] + y))
            if A:
                sheet.putpixel((4 * 16 + x, y0 + y),
                               (int(R * 0.62), int(G * 0.66), min(255, int(B * 0.78) + 6), A))
    new = v + 1
    sheet.save(f'{out}/our-art-v{new}.png')
    data = dict(old); data['version'] = new; data['image'] = f'our-art-v{new}.png'
    data['note'] = old['note'] + (f' v{new} adds the CTL-963 deep cave finds (Mined/Gold ore, Mined/Jade, Mined/Shell '
                                  f'fossil, Mined/Fern fossil, 16 x 16; Cave/Deep rock, 16 x 16: the quarry rock tinted '
                                  f'darker for floors 21+; drawn by docs/design/tools/gen_deep_finds.py) in a row under '
                                  f'v{v} at y {y0}; earlier rects are unchanged.')
    data['sprites'] = dict(old['sprites'])
    for i, name in enumerate(NAMES + ['Cave/Deep rock']):
        data['sprites'][name] = {'x': i * 16, 'y': y0, 'w': 16, 'h': 16}
    json.dump(data, open(f'{out}/our-art-v{new}.json', 'w'), indent=1)
    print(new, y0)
