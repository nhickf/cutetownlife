#!/usr/bin/env python3
"""CTL-877: adds the AI neighbours' spots to village-v1.tmj's `spawns` layer (point objects, like `pilar`).

Neighbours (AI players) are drawn at the place their brain's action happens; these are the outdoor places that have
no map object of their own (the rest use the doors' spawns, the jobs board, the traps, the forge and the junkshop):

  nb-stall-1..4  on the plaza, in a row east of "Your stall" (a neighbour's stall: a neighbour stands at its own)
  nb-farm        open ground south of "Your farm" (a neighbour farmer's field; only server worlds have one)
  nb-animals     beside it (a neighbour butcher's coop and pen; not the Coop and Pen objects of the player)
  nb-jobs        west of the jobs board (the side jobs' site)
  nb-pond        the bank above the pond, facing the water
  nb-river       the river's west bank
  nb-pier        the end of the fishing dock
  nb-home-1..4   where a neighbour walks off to at night: Nita's house, Marco's house (neither is a roster villager)
                 and the two ends of the east-west road at the map's edges

Every spot is a walkable tile (a collision rect over its centre or a water tile blocks, a bridge or pier wins over
water) reachable from `player-start`, on no other spawn, door or `use` object (the pier lies over the pond's fishing area). Run from anywhere; safe to run twice (a
spawn that is already there is left alone). Nothing else in the map changes.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"
TILE = 16
# name -> tile (column, row); the spawn is the tile's centre, as every other spawn.
SPOTS = {
    "nb-stall-1": (30, 12),
    "nb-stall-2": (32, 12),
    "nb-stall-3": (34, 12),
    "nb-stall-4": (36, 12),
    "nb-farm": (8, 32),
    "nb-animals": (14, 32),
    "nb-jobs": (19, 10),
    "nb-pond": (56, 35),
    "nb-river": (46, 20),
    "nb-pier": (58, 46),
    "nb-home-1": (4, 44),
    "nb-home-2": (58, 19),
    "nb-home-3": (0, 31),
    "nb-home-4": (63, 31),
}


def covers(o, px, py):
    return o["x"] <= px < o["x"] + o.get("width", 0) and o["y"] <= py < o["y"] + o.get("height", 0)


def walkable_grid(village):
    """The CollisionGrid's rule (core:render): blocked by a collision rect over the centre, or by a `blocked` tile."""
    width, height = village["width"], village["height"]
    ts = village["tilesets"][0]
    first = ts["firstgid"]
    blocked_ids = {
        t["id"]
        for t in ts.get("tiles", [])
        if any(p["name"] == "blocked" and p["value"] for p in t.get("properties", []))
    }
    layers = {l["name"]: l for l in village["layers"]}
    tile_layers = [l for l in village["layers"] if l["type"] == "tilelayer"]
    grid = [[True] * width for _ in range(height)]
    for y in range(height):
        for x in range(width):
            cx, cy = x * TILE + TILE // 2, y * TILE + TILE // 2
            by_rect = any(covers(o, cx, cy) for o in layers["collision"]["objects"])
            bridged = any(covers(o, cx, cy) for o in layers["bridges"]["objects"])
            by_tile = False
            if not bridged:
                for l in tile_layers:
                    gid = l["data"][y * width + x] & 0x0FFFFFFF
                    if gid > 0 and (gid - first) in blocked_ids:
                        by_tile = True
            grid[y][x] = not (by_rect or by_tile)
    return grid


def reachable(grid, start):
    seen = {start}
    queue = [start]
    while queue:
        x, y = queue.pop()
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= ny < len(grid) and 0 <= nx < len(grid[0]) and grid[ny][nx] and (nx, ny) not in seen:
                seen.add((nx, ny))
                queue.append((nx, ny))
    return seen


def patch_village():
    path = MAPS / "village-v1.tmj"
    village = json.loads(path.read_text())
    layers = {l["name"]: l for l in village["layers"] if l["type"] == "objectgroup"}
    spawns = layers["spawns"]["objects"]
    have = {o["name"] for o in spawns}
    grid = walkable_grid(village)
    start = next(o for o in spawns if o["name"] == "player-start")
    reach = reachable(grid, (start["x"] // TILE, start["y"] // TILE))
    nid = village["nextobjectid"]
    for name, (tx, ty) in SPOTS.items():
        if name in have:
            continue
        assert grid[ty][tx], f"{name}: tile {tx},{ty} is blocked"
        assert (tx, ty) in reach, f"{name}: tile {tx},{ty} isn't reachable from player-start"
        centre = (tx * TILE + TILE // 2, ty * TILE + TILE // 2)
        for o in layers["objects"]["objects"]:
            uses = [p["value"] for p in o.get("properties", []) if p["name"] == "use"]
            # The fishing areas (pond, river) cover water the pier runs over; nothing else may lie under a spot.
            if (uses and uses != ["fish"]) or o.get("type") == "tall":
                assert not covers(o, *centre), f"{name}: tile {tx},{ty} is under {o.get('name')}"
        for o in spawns:
            assert (o["x"] // TILE, o["y"] // TILE) != (tx, ty), f"{name}: same tile as spawn {o['name']}"
        for o in layers["doors"]["objects"]:
            assert not covers(o, *centre), f"{name}: tile {tx},{ty} is on door {o['name']}"
        spawns.append(
            {"id": nid, "name": name, "x": centre[0], "y": centre[1], "width": 0, "height": 0, "point": True}
        )
        nid += 1
    village["nextobjectid"] = nid
    path.write_text(json.dumps(village, indent=1) + "\n")


if __name__ == "__main__":
    patch_village()
