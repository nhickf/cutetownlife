#!/usr/bin/env python3
"""CTL-808: puts the butcher's coop door (`use: coop`) and pen gate (`use: pen`) on the village map, on the walkable
row just south of the lot's buildings (gen_village.py: `lot('building/coop', 9, 13, 15, ...)` and
`lot('building/barn', 13, 18, 15, ...)`, bottom edge on tile row 15, the farm lane's sand on rows 16 to 18).
Run from anywhere; safe to run twice.

Each object is 32 x 16 px and has no collision: you stand on the lane (row 16) and the context button says Feed all.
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
    if any(o.get("name") in ("Coop", "Pen") and any(p["name"] == "use" for p in o.get("properties", []))
           for o in objects):
        return
    nid = village["nextobjectid"]
    # Tiles (10..11, 15) under the coop's door (the building spans x 146..206) and (15..16, 15) under the barn's
    # gate (x 216..281); the lane below (row 16) is open sand.
    objects.append(obj(nid, "Coop", 160, 240, 32, 16, [prop("sprite", "farm/coop-door"), prop("use", "coop")]))
    objects.append(obj(nid + 1, "Pen", 240, 240, 32, 16, [prop("sprite", "farm/pen-gate"), prop("use", "pen")]))
    village["nextobjectid"] = nid + 2
    path.write_text(json.dumps(village, indent=1) + "\n")


if __name__ == "__main__":
    patch_village()
