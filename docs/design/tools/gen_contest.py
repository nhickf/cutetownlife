#!/usr/bin/env python3
"""CTL-868 (D-901): the festival dressing as map objects, each tagged with a `festival` property so the world screen
shows it only on a festival day from 12:00 (feature:world's withFestival):

- village-v1.tmj: `festival: bunting` strings across the plaza's top and bottom edges (`Deco/Bunting`, swapped per
  festival on screen), `festival: parol` lanterns beside the four lamp posts (Christmas only) and the contest table
  (`Prop/Contest table`, `use: contest`, `festival: table`, `at: plaza`) west of the fountain.
- cooperative.tmj: the Rainy Day Bazaar's table (`at: indoor`), on the free floor east of the feed bins.

No colliders: like the jobs board, the table doesn't block walking, so paths and the interiors' reach tests are the
same on every day. Run from anywhere; safe to run twice.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"

# Bunting (48 x 12) from the west lamps (x 296) to the east lamps (x 712): eight strings, edge to edge, at the plaza's
# top (just under the lamps' heads) and bottom.
BUNTING_XS = [312 + 48 * i for i in range(8)]
BUNTING_YS = [150, 326]
# The parol (16 x 16) hangs beside each lamp's head (the lamps are 15 x 31 at these top-left corners).
LAMPS = [(296, 145), (712, 145), (296, 321), (712, 321)]
# The contest table (32 x 24): the plaza's open ground west of the fountain; in the cooperative, row 6 east of the
# feed bins (tiles 3..4), reached from the floor above it.
PLAZA_TABLE = (360, 232)
COOP_TABLE = (48, 88)


def prop(name, value, kind="string"):
    return {"name": name, "type": kind, "value": value}


def sprite(nid, name, x, y, w, h, props):
    return {"id": nid, "name": name, "type": "sprite", "x": x, "y": y, "width": w, "height": h, "rotation": 0,
            "visible": True, "properties": props}


def patch(map_name, build):
    path = MAPS / map_name
    tmj = json.loads(path.read_text())
    objects = next(l for l in tmj["layers"] if l["type"] == "objectgroup" and l["name"] == "objects")["objects"]
    if any(any(p["name"] == "festival" for p in o.get("properties", [])) for o in objects):
        return
    nid = tmj["nextobjectid"]
    added = build(nid)
    objects.extend(added)
    tmj["nextobjectid"] = nid + len(added)
    path.write_text(json.dumps(tmj, indent=1) + "\n")


def village(nid):
    out = []
    for y in BUNTING_YS:
        for x in BUNTING_XS:
            out.append(sprite(nid + len(out), "Bunting", x, y, 48, 12,
                              [prop("sprite", "Deco/Bunting"), prop("festival", "bunting")]))
    for (lx, ly) in LAMPS:
        out.append(sprite(nid + len(out), "Parol", lx + 10, ly + 2, 16, 16,
                          [prop("sprite", "Deco/Parol"), prop("festival", "parol")]))
    x, y = PLAZA_TABLE
    out.append(sprite(nid + len(out), "Contest table", x, y, 32, 24,
                      [prop("sprite", "Prop/Contest table"), prop("use", "contest"), prop("festival", "table"),
                       prop("at", "plaza")]))
    return out


def cooperative(nid):
    x, y = COOP_TABLE
    return [sprite(nid, "Contest table", x, y, 32, 24,
                   [prop("sprite", "Prop/Contest table"), prop("use", "contest"), prop("festival", "table"),
                    prop("at", "indoor")])]


if __name__ == "__main__":
    patch("village-v1.tmj", village)
    patch("cooperative.tmj", cooperative)
