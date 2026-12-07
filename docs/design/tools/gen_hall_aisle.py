#!/usr/bin/env python3
"""CTL-871: opens an aisle in front of the Chief's desk in village-hall.tmj, as gen_interior.py's village_hall() now
writes it (gen_interior.py needs the packs, so this patches the map in place). Run from anywhere; safe to run twice.

Before, the three council tables stood on tile row 4 under the whole desk (columns 3..8), so the tile in front of the
Chief (column 7) was a table and the desk could only be reached from its side. Now the tables stand on columns 4..5
and 8..11, leaving columns 6 and 7 free in front of the desk and columns 2..3 free past the board to the back of the
room (the records shelf); the councilor seats follow their tables (row 5, 10 px in, so they never cover a tile's
centre). InteriorPathsTest (feature:world) holds every interior to it.
"""
import json
import pathlib

MAPS = pathlib.Path(__file__).resolve().parents[1] / "maps"

# Tile column of each table's left edge (dx 0); the one with `use: council` is the outer right one.
TABLES = (4, 8, 10)
COUNCIL = 10
SEATS = (4, 5, 8, 9, 10, 11)


def prop(name, value, kind="string"):
    return {"name": name, "type": kind, "value": value}


def patch_hall():
    path = MAPS / "village-hall.tmj"
    hall = json.loads(path.read_text())
    groups = {layer["name"]: layer for layer in hall["layers"] if layer["type"] == "objectgroup"}
    objects = groups["objects"]["objects"]
    collision = groups["collision"]["objects"]
    tables = [o for o in objects if o.get("name") == "council table"]
    seats = [o for o in objects if o.get("name") == "councilor seat"]
    assert len(tables) == len(TABLES) and len(seats) == len(SEATS), "the hall changed: update this script"

    def move(obj, x):
        # Its collider spans the sprite's width and ends on its bottom edge (gen_interior.py's put).
        bottom = obj["y"] + obj["height"]
        for c in collision:
            if c["x"] == obj["x"] and c["width"] == obj["width"] and c["y"] + c["height"] == bottom:
                c["x"] = x
        obj["x"] = x

    for obj, tx in zip(sorted(tables, key=lambda o: o["id"]), TABLES):
        move(obj, tx * 16)
        props = [p for p in obj["properties"] if p["name"] != "use"]
        if tx == COUNCIL:
            props.append(prop("use", "council"))
        obj["properties"] = props
    for obj, tx in zip(sorted(seats, key=lambda o: o["id"]), SEATS):
        move(obj, tx * 16 + 10)
    path.write_text(json.dumps(hall, indent=1) + "\n")


if __name__ == "__main__":
    patch_hall()
