#!/usr/bin/env python3
"""CTL-890 (D-904): the festival food cart as a map object on the village's plaza, east edge.

One sprite object "Food cart" (32 x 32, `Prop/Food cart`; the world screen swaps it to `Prop/Food cart christmas` at the
Christmas Festival), tagged `festival: cart` so feature:world's withFestival keeps it only on a festival day from 12:00
to 21:00 (the Rainy Day Bazaar's too: it stands outside), and `use: foodcart` (not `cart`: that is the quarry's storage
cart). No collider, like the contest table, so paths are the same on every day. It stands on open ground between the
fountain and the east lamps (x 712), clear of the cooperative door's path (x 661..677) and the bunting rows.
Run from anywhere; safe to run twice.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"
CART = (680, 232)


def prop(name, value):
    return {"name": name, "type": "string", "value": value}


def main():
    path = MAPS / "village-v1.tmj"
    tmj = json.loads(path.read_text())
    objects = next(l for l in tmj["layers"] if l["type"] == "objectgroup" and l["name"] == "objects")["objects"]
    if any(any(p["name"] == "festival" and p["value"] == "cart" for p in o.get("properties", [])) for o in objects):
        return
    nid = tmj["nextobjectid"]
    x, y = CART
    objects.append({"id": nid, "name": "Food cart", "type": "sprite", "x": x, "y": y, "width": 32, "height": 32,
                    "rotation": 0, "visible": True,
                    "properties": [prop("sprite", "Prop/Food cart"), prop("use", "foodcart"),
                                   prop("festival", "cart")]})
    tmj["nextobjectid"] = nid + 1
    path.write_text(json.dumps(tmj, indent=1) + "\n")


if __name__ == "__main__":
    main()
