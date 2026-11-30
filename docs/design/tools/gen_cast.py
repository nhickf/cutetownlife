# Composes the D-1601 cast from the Cozy People layer sheets (purchased pack, in-game use only: the output stays
# outside the repo, like the atlas). A recipe is: base (char1..8, the skin tone), eyes colour, hair style + colour,
# clothes layers (style + colour, bottom first), shoes colour and accessories. Every sheet uses the same 32 x 32 frame
# grid (walk: 8 frames x 4 rows, down / up / right / left), so stacking the layers cell by cell gives every animation.
# Kids (stage "child") use a shorter body: 4 rows taken out of the torso of every frame, head and feet kept (our edit).
# Usage: python3 -I gen_cast.py <Character v.2 dir> <recipes.json> <out-dir>
#   writes <out-dir>/<id>.png (the full 256 x 1568 sheet), cast-preview.png (front frames, 4x) and portraits.png
import json, os, sys
from PIL import Image

W, H = 256, 1568

def layer(root, sub, name, idx):
    for cand in (name, name + ' '):
        p = os.path.join(root, sub, cand + '.png')
        if os.path.exists(p):
            im = Image.open(p).convert('RGBA')
            return im.crop((W * idx, 0, W * idx + W, H))
    raise FileNotFoundError(f'{sub}/{name}')

def shorten(sheet, cut=4, at=20):
    out = Image.new('RGBA', sheet.size, (0, 0, 0, 0))
    for fy in range(0, H, 32):
        for fx in range(0, W, 32):
            cell = sheet.crop((fx, fy, fx + 32, fy + 32))
            top = cell.crop((0, 0, 32, at)); bottom = cell.crop((0, at + cut, 32, 32))
            out.alpha_composite(top, (fx, fy + cut)); out.alpha_composite(bottom, (fx, fy + at + cut))
    return out

def compose(root, r):
    sheet = Image.open(os.path.join(root, 'characters', f"char{r['base']}.png")).convert('RGBA')
    sheet.alpha_composite(layer(root, 'eyes', 'eyes', r.get('eyes', 4)))
    for c in r.get('clothes', []):
        sheet.alpha_composite(layer(root, 'clothes', c[0], c[1]))
    if 'shoes' in r:
        sheet.alpha_composite(layer(root, 'clothes', 'shoes', r['shoes']))
    if 'hair' in r:
        sheet.alpha_composite(layer(root, 'hair', r['hair'][0], r['hair'][1]))
    for a in r.get('acc', []):
        sheet.alpha_composite(layer(root, 'acc', a[0], a[1]))
    if r.get('stage') == 'child':
        sheet = shorten(sheet)
    return sheet

if __name__ == '__main__':
    root, recipes, out = sys.argv[1], json.load(open(sys.argv[2])), sys.argv[3]
    os.makedirs(out, exist_ok=True)
    cast = recipes['cast']
    prev = Image.new('RGBA', (36 * len(cast), 36), (201, 180, 138, 255))
    port = Image.new('RGBA', (34 * len(cast), 34), (201, 180, 138, 255))
    for i, r in enumerate(cast):
        s = compose(root, r); s.save(os.path.join(out, r['id'] + '.png'))
        prev.alpha_composite(s.crop((0, 0, 32, 32)), (36 * i + 2, 2))
        port.alpha_composite(s.crop((0, 0, 32, 32)).crop((4, 0, 28, 24)).resize((24, 24)), (34 * i + 5, 5))
    prev.resize((prev.width * 4, prev.height * 4), Image.NEAREST).save(os.path.join(out, 'cast-preview.png'))
