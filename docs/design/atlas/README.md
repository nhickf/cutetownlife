# Atlas inputs

What the Build atlas workflow (`.github/workflows/build-atlas.yml`) reads to build sprite atlas vN:

- `sprites.json`, `interior-v1.json`, `characters-v1.json`, `cast-v1.json`: pack sprite lists (pack, file, rect).
  Pack pixels never live in git; only these lists do.
- `our-art-vN.png` + `our-art-vN.json`: our own art, drawn by scripts in `docs/design/tools/`. The highest N is used.

Any push to develop that changes this folder builds the next atlas and pins `gradle/atlas.properties`. Never edit
that pin by hand.
