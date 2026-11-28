# Wet terrain: a recoloured copy of the Cozy Farm terrain block, used while it rains and for a while after.
# The atlas script applies this to the pack image and writes the result into the Atlas on Drive (never into git).
#   python3 -I wet_terrain.py <packs>/farm/full\ version/tiles/tiles.png out.png
import sys
from PIL import Image
SRC, OUT = sys.argv[1], sys.argv[2]
im = Image.open(SRC).convert('RGBA')
# Only the spring/summer terrain block (cols 0-12, rows 0-17): grass, light dirt, soil, water edges.
X1, Y1 = 13 * 16, 18 * 16
def wet(p):
    r, g, b, a = p
    if a == 0:
        return p
    dirt = r > g and r > b            # brown family: roads, soil, banks
    k = 0.86 if dirt else 0.95        # wet dirt goes darker than wet grass
    r, g, b = int(r * k), int(g * k), int(b * k)
    if dirt:
        b = min(255, b + 6)           # a hint of sky in the mud
    return (r, g, b, a)
out = im.copy()
px = out.load()
for y in range(Y1):
    for x in range(X1):
        px[x, y] = wet(px[x, y])
# sheen: one light pixel on dirt tiles, every 7th pixel on a diagonal, so wet roads glint
for y in range(Y1):
    for x in range(X1):
        r, g, b, a = px[x, y]
        if a and r > g and r > b and (x * 3 + y * 5) % 53 == 0:
            px[x, y] = (min(255, r + 40), min(255, g + 40), min(255, b + 55), a)
out.save(OUT)
