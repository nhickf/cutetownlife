# Draws the cooked dishes the packs don't have (our own art, pack palette, dark outline like the item icons) and
# appends them to the our-art sheet as a new row under v13. D-1301 (v14): fried egg with rice, vegetable stew, grilled
# fish, fruit shake, chicken soup (the design doc's first dishes and Mel's eatery menu).
# Usage: python3 -I gen_food.py <our-art-v13.png> <out-dir>
#   writes <out-dir>/our-art-v14.png, <out-dir>/food-v14.json (the new rects) and food-preview.png (6x)
# Generated in code, so it counts as AI-made for the store AI-content question (like the v1-v13 art).
import json, sys
from PIL import Image

C = {'o': (59, 42, 38), 'w': (242, 242, 236), 'W': (210, 210, 200), 'y': (242, 193, 78), 'Y': (255, 236, 160),
     'b': (90, 155, 224), 'B': (60, 110, 180), 'r': (200, 72, 60), 'R': (150, 50, 44), 'g': (110, 160, 80),
     'G': (80, 120, 60), 'n': (176, 120, 72), 'N': (122, 74, 42), 'k': (230, 150, 70), 'p': (240, 170, 190),
     'c': (242, 230, 201), 's': (150, 150, 160), 'e': (210, 120, 90)}

def fix(rows):
    rows = [r.ljust(16, '.')[:16] for r in rows]
    assert len(rows) == 16
    return rows

EGG_RICE = fix([  # a plate: white rice and a fried egg
    "", "", "", "", "....oooooooo",
    "..oowwwwwwwwoo", ".owwwooowwWWwwo", ".owwoYYYoWWWWwo", ".owwoYyYoWWWWwo", ".owwoYYYoWWWWwo",
    ".owwwooowwWWwwo", "..oowwwwwwwwoo", "....oooooooo", "", "", ""])

STEW = fix([  # a bowl of stew: eggplant, pumpkin, tomato
    "", "", "", "", "..oooooooooooo", ".oekkrreeppkkeo", ".oekpkkrrekkeeo", "..oNNNNNNNNNNo",
    "..oNnnnnnnnnNo", "...oNnnnnnnNo", "....oNNNNNNo", ".....oooooo", "", "", "", ""])

FISH = fix([  # a grilled fish on a plate with grill marks
    "", "", "", "", "", "...oooooooooo", "..osssooossso.o", ".osoNsNsNsssoko",
    ".osssNsNsNsssoko", "..osssooossso.o", "...oooooooooo", ".oowwwwwwwwwwoo", "..oooooooooooo", "", "", ""])

SHAKE = fix([  # a tall glass: mango shake with a straw
    "", ".........oo", "........or", ".......or", "....oooooooo", "....oYYYYYYo", "....oyyyyyyo",
    "....oyyyyyyo", "....oyyyyyyo", "....okkkkkko", "....oyyyyyyo", ".....oyyyyo", ".....oyyyyo",
    "......oooo", "", ""])

SOUP = fix([  # a bowl of chicken soup with steam
    "", "....o..o..o", "...o..o..o", "", "..oooooooooooo", ".ocykcgcykcckco", ".occcyccgcckcco",
    "..obbbbbbbbbbo", "..obBBBBBBBBbo", "...obBBBBBBbo", "....obbbbbbo", ".....oooooo", "", "", "", ""])

ART = [('Dish/Fried egg with rice', EGG_RICE), ('Dish/Vegetable stew', STEW), ('Dish/Grilled fish', FISH),
       ('Dish/Fruit shake', SHAKE), ('Dish/Chicken soup', SOUP)]

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    v13 = Image.open(src).convert('RGBA'); y0 = v13.height; h = 16
    sheet = Image.new('RGBA', (v13.width, y0 + h), (0, 0, 0, 0)); sheet.alpha_composite(v13, (0, 0))
    rects, x0 = {}, 0
    for name, g in ART:
        for y, row in enumerate(g):
            for x, c in enumerate(row):
                if c != '.': sheet.putpixel((x0 + x, y0 + y), C[c] + (255,))
        rects[name] = {'x': x0, 'y': y0, 'w': 16, 'h': 16}; x0 += 16
    sheet.save(f'{out}/our-art-v14.png'); json.dump(rects, open(f'{out}/food-v14.json', 'w'), indent=1)
    prev = sheet.crop((0, y0, x0, y0 + h)); bg = Image.new('RGBA', prev.size, (201, 180, 138, 255)); bg.alpha_composite(prev)
    bg.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(f'{out}/food-preview.png')
