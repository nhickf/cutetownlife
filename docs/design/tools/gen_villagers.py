#!/usr/bin/env python3
"""CTL-863: adds the three villager spawns to village-v1.tmj's `spawns` layer: `pilar` beside the plaza fountain
(Grandma Pilar stands there 07:00-17:00), `ramon` south of the forge and `joel` south of the junkshop (both stand at
their counters in their hours). Point objects like `stop-door`. Run from anywhere; safe to run twice (a spawn that is
already there is left alone). Refuses a spot that is a blocked tile (a collision rect over the tile's centre), is on
another spawn's tile, or is on a door.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"
TILE = 16
SPAWNS = {"pilar": (480, 264), "ramon": (448, 328), "joel": (544, 328)}


def covers(o, px, py):
    return o["x"] <= px < o["x"] + o.get("width", 0) and o["y"] <= py < o["y"] + o.get("height", 0)


def check(village, name, x, y):
    tx, ty = x // TILE, y // TILE
    centre = (tx * TILE + TILE // 2, ty * TILE + TILE // 2)
    layers = {layer["name"]: layer for layer in village["layers"] if layer["type"] == "objectgroup"}
    for o in layers["collision"]["objects"]:
        assert not covers(o, *centre), f"{name}: tile {tx},{ty} is blocked by collision {o['id']}"
    for o in layers["objects"]["objects"]:
        if any(p["name"] == "use" for p in o.get("properties", [])) or o.get("type") == "tall":
            assert not covers(o, *centre), f"{name}: tile {tx},{ty} is under {o.get('name')}"
    for lname in ("spawns", "doors"):
        for o in layers[lname]["objects"]:
            if o.get("name") in SPAWNS and lname == "spawns":
                continue
            ox, oy = o["x"], o["y"]
            same = (ox // TILE, oy // TILE) == (tx, ty) if o.get("width", 0) == 0 else covers(o, *centre)
            assert not same, f"{name}: tile {tx},{ty} is on {lname} {o.get('name')}"


def patch_village():
    path = MAPS / "village-v1.tmj"
    village = json.loads(path.read_text())
    spawns = next(layer for layer in village["layers"] if layer["name"] == "spawns")["objects"]
    have = {o["name"] for o in spawns}
    nid = village["nextobjectid"]
    for name, (x, y) in SPAWNS.items():
        if name in have:
            continue
        check(village, name, x, y)
        for o in spawns:
            assert (o["x"] // TILE, o["y"] // TILE) != (x // TILE, y // TILE), f"{name}: same tile as {o['name']}"
        spawns.append({"id": nid, "name": name, "x": x, "y": y, "width": 0, "height": 0, "point": True})
        nid += 1
    village["nextobjectid"] = nid
    path.write_text(json.dumps(village, indent=1) + "\n")


if __name__ == "__main__":
    patch_village()
