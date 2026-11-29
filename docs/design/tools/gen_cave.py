# Draws the cave art the packs don't have (our own art, pack palette, dark outline like the item icons) and appends
# it to the our-art sheet as a new row under v9. D-1103 (v10): the cave floor and wall tiles, the ladder down, the
# elevator, the ore glint, falling dust, the hard hat, the lamp and the support beam.
# Usage: python3 -I gen_cave.py <our-art-v9.png> <out-dir>
#   writes <out-dir>/our-art-v10.png, <out-dir>/cave-v10.json (the new rects) and cave-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v9 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (122, 74, 42), 'W': (90, 54, 34), 'l': (176, 120, 72), 'c': (242, 230, 201),
     's': (150, 150, 160), 'S': (100, 100, 112), 'y': (242, 193, 78), 'Y': (255, 236, 160), 'r': (200, 72, 60),
     'd': (74, 62, 58), 'D': (52, 44, 42), 'k': (96, 82, 74), 'K': (122, 106, 94), 'h': (34, 28, 28),
     'u': (196, 176, 150)}

def grid(rows):
    return [list(r) for r in rows]

FLOOR = grid([  # packed dark earth with a few pebbles; tiles seamlessly
    "dddddkdddddddddd", "ddDddddddddDdddd", "dddddddkKddddddd", "ddddddddkdddDddd",
    "dkdddDdddddddddd", "dddddddddddddkdd", "ddddddddDdddddKd", "dDddddddddddddkd",
    "dddddkkddddddddd", "dddddKkddddDdddd", "dddddddddddddddd", "ddDdddddddkddddd",
    "dddddddddddKdddd", "dddkddddDddddddd", "ddddddddddddddDd", "dDdddddddddddddd"])

WALL = grid([  # the rock face along the top of a floor: lit ledge, cracked face, dark foot
    "KKKKKKKKKKKKKKKK", "KuKKKKKKuKKKKKuK", "kkkkkkkkkkkkkkkk", "kkkDkkkkkkkDkkkk",
    "kkkDkkkkkkDkkkkk", "kkkkDkkkkkDkkkkk", "kkkkkkkkkkkkkDkk", "kDkkkkkkkkkkkDkk",
    "kDkkkkkDkkkkkkkk", "kkkkkkDkkkkkkkkk", "kkkkkkkkkkkkkkkk", "DDDDDDDDDDDDDDDD",
    "DDhDDDDDDDhDDDDD", "hhhhhhhhhhhhhhhh", "dddddddddddddddd", "dddddddddddddddd"])

LADDER = grid([  # a square hole in the floor with the top of a wooden ladder
    "dddddddddddddddd", "ddoooooooooooodd", "dodhhhhhhhhhhhod", "dohwhhhhhhhhwhod",
    "dohwllllllllwhod", "dohwhhhhhhhhwhod", "dohwhhhhhhhhwhod", "dohwllllllllwhod",
    "dohwhhhhhhhhwhod", "dohwhhhhhhhhwhod", "dohwllllllllwhod", "dohwhhhhhhhhwhod",
    "dohhhhhhhhhhhhod", "ddoooooooooooodd", "dddddddddddddddd", "dddddddddddddddd"])

ELEVATOR = grid([  # a wooden lift cage with a rope, seen from the front (16 x 24)
    "......oooo......", "......oSSo......", "......oSSo......", "...oooooooooo...",
    "...owwwwwwwwo...", "...oooooooooo...", "....o..o...o....", "....o..o...o....",
    "...oooooooooo...", "...olo....olo...", "...olo....olo...", "...ollllllllo...",
    "...olo....olo...", "...olo....olo...", "...olo....olo...", "...ollllllllo...",
    "...olo....olo...", "...olo....olo...", "...olo....olo...", "...oooooooooo...",
    "...owwwwwwwwo...", "...oWWWWWWWWo...", "...oooooooooo...", "................"])

GLINT = grid([  # a sparkle over a rock with ore in it (8 x 8)
    "...o....", "..oYo...", ".oYyYo..", "oYyyyYo.", ".oYyYo..", "..oYo...", "...o....", "........"])

DUST = grid([  # dust falling from the ceiling: specks in three columns, thinning out
    "uu..u.uu..uu.u..", ".u...uu....u..u.", "u.u...u..u..u...", "..u..u....u...u.",
    ".u.......u..u...", "...u..u.....u...", "u.....u..u......", "...u.....u...u..",
    ".......u....u...", "..u.........u...", "......u..u......", "....u...........",
    "..........u.....", "......u.........", "................", "................"])

HAT = grid([  # a yellow hard hat with a brim and a ridge
    "................", "................", "................", ".....oooooo.....",
    "....oYyyyyyo....", "...oYyyoyyyyo...", "...oYyyoyyyyo...", "..oyyyyoyyyyyo..",
    "..oyyyyoyyyyyo..", "..oyyyyyyyyyyo..", "oooooooooooooooo", "oyyyyyyyyyyyyyyo",
    "oooooooooooooooo", "................", "................", "................"])

LAMP = grid([  # a hanging oil lamp: handle, cap, glass with the flame, base
    "......oooo......", ".....o....o.....", ".....o....o.....", "....oooooooo....",
    "....oSSSSSSo....", "....oooooooo....", "....ocYYYYco....", "....ocYyyYco....",
    "....ocyrryco....", "....ocyrryco....", "....ocYyyYco....", "....oooooooo....",
    "....oSSSSSSo....", "...oooooooooo...", "................", "................"])

BEAM = grid([  # a support beam: two posts and a crossbar with an iron band
    "................", "................", "oooooooooooooooo", "ollllllllllllllo",
    "owwwwwwwwwwwwwwo", "oooooooooooooooo", ".olwo......olwo.", ".olwo......olwo.",
    ".oSSo......oSSo.", ".olwo......olwo.", ".olwo......olwo.", ".olwo......olwo.",
    ".olwo......olwo.", ".oooo......oooo.", "................", "................"])

ART = [('Tile/Cave floor', FLOOR), ('Tile/Cave wall', WALL), ('Prop/Ladder down', LADDER),
       ('Prop/Elevator', ELEVATOR), ('Mark/Ore glint', GLINT), ('FX/Dust', DUST), ('Icon/Hard hat', HAT),
       ('Icon/Lamp', LAMP), ('Icon/Support beam', BEAM)]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v9 = Image.open(src).convert('RGBA'); y0 = v9.height; h = 24
    sheet = Image.new('RGBA', (v9.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v9, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        w = len(g[0]); assert all(len(r) == w for r in g), name
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': w, 'h': len(g)}; x0 += w
    sheet.save(f'{out}/our-art-v10.png'); json.dump(rects, open(f'{out}/cave-v10.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (176, 140, 96, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/cave-preview.png')
