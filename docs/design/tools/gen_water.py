#!/usr/bin/env python3
"""CTL-870: water blocks, the bridge and the fishing dock cross it, in village-v1.tmj. Run from anywhere; safe to run
twice. No tile changes: only tile properties and objects.

- Every farm-terrain tile that shows water is `blocked`: the whole-water tile (as before) and the river's and the
  pond's edge and corner tiles (gen_village.py's `look['W']`), so the player's feet stop on the bank instead of
  standing half in the river.
- A `bridges` object layer: a rectangle each (type `bridge` or `pier`) whose tiles are walkable over the water under
  them (core:render's CollisionGrid). The bridge spans the main road's three rows from bank to bank; the dock runs
  from the pond's south bank onto the water.
- The bridge and dock sprites get `ground: true`: drawn with the ground, under the player walking on them.
- The river's and the pond's fishing spots (`use: fish`) take in their edge tiles, so the bank is still in reach.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"
COLS = 864 // 16


def gid(c, r):
    return 1 + r * COLS + c


# gen_village.py's water tiles: the whole-water tile and the edge / corner patterns around it.
WATER = sorted({gid(0, 12), gid(1, 12), gid(2, 12), gid(0, 13), gid(2, 13), gid(0, 14), gid(1, 14), gid(2, 14),
                gid(3, 13), gid(4, 13), gid(10, 13), gid(11, 13), gid(4, 12), gid(3, 12), gid(12, 13)})

T = 16
# (name, type, tile x, tile y, tiles wide, tiles high)
WALKWAYS = [
    ("Bridge", "bridge", 47, 30, 6, 3),         # the main road's rows 30..32, bank (46) to bank (53)
    ("Fishing dock", "pier", 58, 40, 2, 7),     # the dock's deck, from the south bank (row 47) to row 40
]
# The fishing spots with their edge tiles: the river's columns 47..52, the pond's 54..63 x rows 36..46.
SPOTS = {"River": (47, 0, 6, 48), "Pond": (54, 36, 10, 11)}


def prop(name, value, kind="string"):
    return {"name": name, "type": kind, "value": value}


def patch_village():
    path = MAPS / "village-v1.tmj"
    village = json.loads(path.read_text())
    terrain = village["tilesets"][0]
    terrain["tiles"] = [{"id": g - 1, "properties": [prop("blocked", True, "bool")]} for g in WATER]

    layers = village["layers"]
    objects = next(l for l in layers if l["name"] == "objects")["objects"]
    for o in objects:
        sprite = next((p["value"] for p in o.get("properties", []) if p["name"] == "sprite"), None)
        if sprite in ("prop/bridge", "prop/dock") and not any(p["name"] == "ground" for p in o["properties"]):
            o["properties"].append(prop("ground", True, "bool"))
        if o.get("type") == "fish" and o["name"] in SPOTS:
            x, y, w, h = SPOTS[o["name"]]
            o.update({"x": x * T, "y": y * T, "width": w * T, "height": h * T})

    if not any(l["name"] == "bridges" for l in layers):
        nid = village["nextobjectid"]
        walkways = []
        for name, kind, x, y, w, h in WALKWAYS:
            walkways.append({"id": nid, "name": name, "type": kind, "x": x * T, "y": y * T, "width": w * T,
                             "height": h * T, "rotation": 0, "visible": True})
            nid += 1
        village["nextobjectid"] = nid
        layers.append({"id": village["nextlayerid"], "name": "bridges", "type": "objectgroup", "draworder": "topdown",
                       "objects": walkways, "opacity": 1, "visible": False, "x": 0, "y": 0})
        village["nextlayerid"] += 1
    path.write_text(json.dumps(village, indent=1) + "\n")


if __name__ == "__main__":
    patch_village()
