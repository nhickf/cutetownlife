#!/usr/bin/env python3
"""CTL-806: puts Ramon's forge (`use: blacksmith`) and Joel's junkshop (`use: junkshop`) beside the jeep stop in
village-v1.tmj (D-1104: the junkshop is by the tricycle line; the forge's place comes with its map ticket), and makes
the Village Hall's records shelf the Village Fund (`use: fund`, as gen_interior.py now writes it). Run from anywhere;
safe to run twice.

Placeholder art: the sprites are names the atlas lacks, so the renderer draws coloured boxes.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"


def prop(name, value, kind="string"):
    return {"name": name, "type": kind, "value": value}


def obj(oid, name, x, y, w, h, props):
    return {"id": oid, "name": name, "type": "sprite", "x": x, "y": y, "width": w, "height": h, "rotation": 0,
            "visible": True, "properties": props}


def patch_village():
    path = MAPS / "village-v1.tmj"
    village = json.loads(path.read_text())
    layers = {layer["name"]: layer for layer in village["layers"] if layer["type"] == "objectgroup"}
    objects = layers["objects"]["objects"]
    if any(o.get("name") == "Blacksmith" for o in objects):
        return
    nid = village["nextobjectid"]
    # West and east of the jeep stop (480, 296), on the open grass of the plaza's south side.
    objects.append(obj(nid, "Blacksmith", 432, 296, 32, 16,
                       [prop("sprite", "town/blacksmith"), prop("use", "blacksmith")]))
    objects.append(obj(nid + 1, "Junkshop", 528, 296, 32, 16,
                       [prop("sprite", "town/junkshop"), prop("use", "junkshop")]))
    village["nextobjectid"] = nid + 2
    path.write_text(json.dumps(village, indent=1) + "\n")


def patch_hall():
    path = MAPS / "village-hall.tmj"
    hall = json.loads(path.read_text())
    for layer in hall["layers"]:
        if layer["type"] != "objectgroup":
            continue
        for o in layer["objects"]:
            if o.get("name") == "records shelf":
                props = o.setdefault("properties", [])
                if not any(p["name"] == "use" for p in props):
                    props.append(prop("use", "fund"))
    path.write_text(json.dumps(hall, indent=1) + "\n")


if __name__ == "__main__":
    patch_village()
    patch_hall()
