#!/usr/bin/env python3
"""CTL-878: adds the present villagers' homes to village-v1.tmj's `spawns` layer (point objects, like `nb-home-1`).

A villager walks their day (feature:world Schedules.kt): home, their counter or post, lunch at the eatery, the plaza in
the evening, home at night. The counters, the eatery and the Village Hall are entered at their doors' spawns, Ramon and
Joel stand at `ramon` and `joel`, the plaza gathers around `pilar` (the fountain). Only the homes are new: where each
villager walks in at night (they are not drawn there). Each is the first free tile nearest a point on the village's
edge of houses:

  home-pilar   north of the Library (the chapel caretaker lives by the plaza)
  home-teddy   east of the Hardware Store
  home-rudy    north-east of the market, on the way to the river
  home-carmen  east of the cooperative
  home-mel     west of the eatery
  home-ramon   west of the jeep stop, behind the forge
  home-joel    south of the junkshop, by the Library

CTL-897 adds the six romance candidates' homes and posts:

  home-dante, home-ivy, home-paolo, home-celine, home-mika  near the School, the Playground and the west houses
  home-raf     in front of Raf's house
  dante        outside the Hardware Store, beside its door
  ivy          beside the Village Hall door (the health desk)
  celine       on the plaza by the market stalls (the bread stand)
  library      beside the Library place (Paolo's post)
  bridge       at the bridge's foot (Raf's post)

Every home is a walkable tile reachable from `player-start`, on no other spawn, door or `use` object (the same checks as
gen_neighbours.py). Run from anywhere; safe to run twice (a spawn already there is left alone). Nothing else changes.
"""
import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from gen_neighbours import MAPS, TILE, covers, reachable, walkable_grid  # noqa: E402

# name -> the tile (column, row) to start the search from; the nearest free tile to it is used.
NEAR = {
    "home-pilar": (40, 21),
    "home-teddy": (48, 40),
    "home-rudy": (40, 6),
    "home-carmen": (46, 8),
    "home-mel": (20, 27),
    "home-ramon": (25, 21),
    "home-joel": (34, 24),
    # CTL-897: the six romance candidates
    "home-dante": (17, 37),
    "home-ivy": (35, 40),
    "home-paolo": (14, 36),
    "home-celine": (37, 40),
    "home-raf": (53, 25),
    "home-mika": (33, 39),
    "dante": (43, 44),
    "ivy": (24, 11),
    "celine": (33, 13),
    "library": (37, 23),
    "bridge": (47, 31),
}


def free(layers, grid, reach, taken, tx, ty):
    if not (0 <= ty < len(grid) and 0 <= tx < len(grid[0])) or not grid[ty][tx] or (tx, ty) not in reach:
        return False
    if (tx, ty) in taken:
        return False
    centre = (tx * TILE + TILE // 2, ty * TILE + TILE // 2)
    for o in layers["objects"]["objects"]:
        uses = [p["value"] for p in o.get("properties", []) if p["name"] == "use"]
        if (uses and uses != ["fish"]) or o.get("type") == "tall":
            if covers(o, *centre):
                return False
    return not any(covers(o, *centre) for o in layers["doors"]["objects"])


def patch_village():
    path = MAPS / "village-v1.tmj"
    village = json.loads(path.read_text())
    layers = {l["name"]: l for l in village["layers"] if l["type"] == "objectgroup"}
    spawns = layers["spawns"]["objects"]
    have = {o["name"] for o in spawns}
    grid = walkable_grid(village)
    start = next(o for o in spawns if o["name"] == "player-start")
    reach = reachable(grid, (start["x"] // TILE, start["y"] // TILE))
    taken = {(o["x"] // TILE, o["y"] // TILE) for o in spawns}
    nid = village["nextobjectid"]
    for name, (nx, ny) in NEAR.items():
        if name in have:
            continue
        found = None
        for d in range(0, 12):
            ring = [
                (nx + dx, ny + dy)
                for dy in range(-d, d + 1)
                for dx in range(-d, d + 1)
                if abs(dx) + abs(dy) == d
            ]
            ring.sort(key=lambda t: (t[1], t[0]))
            found = next((t for t in ring if free(layers, grid, reach, taken, *t)), None)
            if found:
                break
        assert found, f"{name}: no free tile near {nx},{ny}"
        tx, ty = found
        taken.add(found)
        spawns.append(
            {
                "id": nid,
                "name": name,
                "x": tx * TILE + TILE // 2,
                "y": ty * TILE + TILE // 2,
                "width": 0,
                "height": 0,
                "point": True,
            }
        )
        print(f"{name}: tile {tx},{ty}")
        nid += 1
    village["nextobjectid"] = nid
    path.write_text(json.dumps(village, indent=1) + "\n")


if __name__ == "__main__":
    patch_village()
