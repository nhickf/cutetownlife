#!/usr/bin/env python3
"""CTL-804: writes docs/design/maps/quarry.tmj (the open quarry, D-1102) and puts the jeep stop (with its
`stop-door` spawn) into village-v1.tmj. Run from anywhere; safe to run twice.

The quarry is an assembled mock until its art is in the atlas: no tile layers, sprites by name (the renderer draws
coloured boxes for names the atlas lacks). Each rock is a `use: rock` object with a `node` number 0..9; the screen
hides the first `nodesToday` of them, so which rocks are gone follows the engine's count, not a second one.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"
TILE = 16


def prop(name, value, kind="string"):
    return {"name": name, "type": kind, "value": value}


def obj(oid, name, x, y, w, h, kind="sprite", props=None):
    o = {"id": oid, "name": name, "type": kind, "x": x, "y": y, "width": w, "height": h, "rotation": 0, "visible": True}
    if props:
        o["properties"] = props
    return o


def point(oid, name, x, y):
    return {"id": oid, "name": name, "x": x, "y": y, "width": 0, "height": 0, "point": True}


def group(gid, name, objects):
    return {"id": gid, "name": name, "type": "objectgroup", "objects": objects, "opacity": 1, "visible": True, "x": 0, "y": 0}


def stop_props():
    return [prop("sprite", "town/jeep-stop"), prop("use", "stop")]


def quarry():
    w, h = 20, 14
    rocks = []
    for i in range(10):
        x = 48 + 48 * (i % 5)
        y = 88 + 48 * (i // 5)
        rocks.append(obj(10 + i, f"Rock {i + 1}", x, y, 16, 16, props=[prop("use", "rock"), prop("node", i, "int")]))
    objects = rocks + [
        obj(30, "Exit stop", 32, 192, 32, 16, props=stop_props()),
        obj(31, "Mine cart", 256, 176, 24, 16, props=[prop("sprite", "Prop/Mine cart"), prop("use", "cart")]),
        # CTL-805: the cave mouth under the rock face (D-1103); the context button says Enter.
        obj(32, "Cave mouth", 144, 48, 32, 16, props=[prop("use", "cave")]),
    ]
    collision = [
        obj(40, "", 0, 0, w * TILE, 64, "blocked"),
        obj(41, "", 0, 0, TILE, h * TILE, "blocked"),
        obj(42, "", (w - 1) * TILE, 0, TILE, h * TILE, "blocked"),
        obj(43, "", 0, (h - 1) * TILE, w * TILE, TILE, "blocked"),
        obj(44, "", 32, 192, 32, 16, "blocked"),
        obj(45, "", 256, 176, 24, 16, "blocked"),
    ]
    return {
        "type": "map", "version": "1.10", "tiledversion": "1.10.2", "orientation": "orthogonal",
        "renderorder": "right-down", "width": w, "height": h, "tilewidth": TILE, "tileheight": TILE,
        "infinite": False, "tilesets": [], "nextlayerid": 6, "nextobjectid": 60,
        "properties": [prop("name", "quarry"), prop("atlas", "Assets/Atlas/v2")],
        "layers": [
            group(1, "objects", objects),
            group(2, "collision", collision),
            group(3, "spawns", [point(50, "arrive", 72, 176)]),
            group(4, "doors", []),
        ],
    }


def patch_village():
    path = MAPS / "village-v1.tmj"
    village = json.loads(path.read_text())
    layers = {layer["name"]: layer for layer in village["layers"] if layer["type"] == "objectgroup"}
    if any(o.get("name") == "Jeep stop" for o in layers["objects"]["objects"]):
        return
    nid = village["nextobjectid"]
    layers["objects"]["objects"].append(obj(nid, "Jeep stop", 480, 296, 32, 16, props=stop_props()))
    layers["spawns"]["objects"].append(point(nid + 1, "stop-door", 496, 320))
    village["nextobjectid"] = nid + 2
    path.write_text(json.dumps(village, indent=1) + "\n")


if __name__ == "__main__":
    (MAPS / "quarry.tmj").write_text(json.dumps(quarry(), indent=1) + "\n")
    patch_village()
