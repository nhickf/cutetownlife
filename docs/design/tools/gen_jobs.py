#!/usr/bin/env python3
"""CTL-810: puts the jobs board (`use: jobs`, D-204) on the plaza beside the Village Hall door in village-v1.tmj.
Run from anywhere; safe to run twice.

Placeholder art: `town/jobs-board` is a name the atlas lacks, so the renderer draws a coloured box.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"


def prop(name, value, kind="string"):
    return {"name": name, "type": kind, "value": value}


def patch_village():
    path = MAPS / "village-v1.tmj"
    village = json.loads(path.read_text())
    layers = {layer["name"]: layer for layer in village["layers"] if layer["type"] == "objectgroup"}
    objects = layers["objects"]["objects"]
    if any(o.get("name") == "Jobs board" for o in objects):
        return
    nid = village["nextobjectid"]
    # West of the hall's front path (tiles 22..24, x 352..400), under the hall's front wall (y 160), clear of the stall.
    objects.append({"id": nid, "name": "Jobs board", "type": "sprite", "x": 320, "y": 164, "width": 32,
                    "height": 16, "rotation": 0, "visible": True,
                    "properties": [prop("sprite", "town/jobs-board"), prop("use", "jobs")]})
    village["nextobjectid"] = nid + 1
    path.write_text(json.dumps(village, indent=1) + "\n")


if __name__ == "__main__":
    patch_village()
