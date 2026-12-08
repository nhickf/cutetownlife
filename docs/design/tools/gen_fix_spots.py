#!/usr/bin/env python3
"""CTL-892 (D-602, D-903): the five fix spots as map objects on the village.

Each is a 16 x 16 object, type "fix", name "Fix: <spot name>", with `use: fix` and `spot: <FixSpots id>` (core:model's
FixSpots.ALL), no sprite and no collider: feature:world draws a `Prop/Broken fence` or `Prop/Broken roof` decal on it
only while a fix request is open there, and the context button reads Fix there only for the player who took it. They
stand where the player can reach them on foot:
  plaza-fence  (320, 336) the south edge of the plaza
  market-roof  (536, 144) the market's front wall foot, east of its door
  hall-window  (408, 144) the Village Hall's front wall foot, east of its door
  bridge-rail  (736, 480) the bridge's west foot, top row (on the bridge itself the River fishing spot, which
               covers it, would always win the context button)
  farm-fence   (240, 448) east of the plots
Run from anywhere; safe to run twice (a spot already on the map is left alone).
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"
SPOTS = [
    ("plaza-fence", "the plaza fence", 320, 336),
    ("market-roof", "the market roof", 536, 144),
    ("hall-window", "the hall window", 408, 144),
    ("bridge-rail", "the bridge rail", 736, 480),
    ("farm-fence", "the farm fence", 240, 448),
]


def prop(name, value):
    return {"name": name, "type": "string", "value": value}


def main():
    path = MAPS / "village-v1.tmj"
    tmj = json.loads(path.read_text())
    objects = next(l for l in tmj["layers"] if l["type"] == "objectgroup" and l["name"] == "objects")["objects"]
    have = {p["value"] for o in objects for p in o.get("properties", []) if p["name"] == "spot" and o.get("type") == "fix"}
    nid = tmj["nextobjectid"]
    for spot, name, x, y in SPOTS:
        if spot in have:
            continue
        objects.append({"id": nid, "name": "Fix: " + name, "type": "fix", "x": x, "y": y, "width": 16, "height": 16,
                        "rotation": 0, "visible": True,
                        "properties": [prop("use", "fix"), prop("spot", spot)]})
        nid += 1
    tmj["nextobjectid"] = nid
    path.write_text(json.dumps(tmj, indent=1) + "\n")


if __name__ == "__main__":
    main()
