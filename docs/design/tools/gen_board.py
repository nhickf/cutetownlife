#!/usr/bin/env python3
"""CTL-823: hangs the marketplace board (`use: board`, D-302) on the Village Hall's west wall in village-hall.tmj, as
gen_interior.py now writes it (the design doc: the board is at the Village Hall until the town has internet). Run
from anywhere; safe to run twice.

Placeholder art: `board/notice` is a name the atlas lacks, so the renderer draws a coloured box.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"

# Against the west wall (x 0..16), tile column 1, rows 4..5: below the plant, beside the public seats; you read it
# from the floor east of it (tile column 2).
X, Y, W, H = 16, 64, 16, 32


def prop(name, value, kind="string"):
    return {"name": name, "type": kind, "value": value}


def patch_hall():
    path = MAPS / "village-hall.tmj"
    hall = json.loads(path.read_text())
    groups = {layer["name"]: layer for layer in hall["layers"] if layer["type"] == "objectgroup"}
    objects = groups["objects"]["objects"]
    if any(o.get("name") == "Market board" for o in objects):
        return
    nid = hall["nextobjectid"]
    objects.append({"id": nid, "name": "Market board", "type": "sprite", "x": X, "y": Y, "width": W, "height": H,
                    "rotation": 0, "visible": True,
                    "properties": [prop("sprite", "board/notice"), prop("use", "board")]})
    groups["collision"]["objects"].append({"id": nid + 1, "name": "", "type": "blocked", "x": X, "y": Y, "width": W,
                                           "height": H, "rotation": 0, "visible": True})
    hall["nextobjectid"] = nid + 2
    path.write_text(json.dumps(hall, indent=1) + "\n")


if __name__ == "__main__":
    patch_hall()
