---
name: art-dev
description: Adds the art a Cute Town Life ticket needs from the purchased packs only (pack sprite rects in the atlas sprite lists). Never draws new art. Use when a screen needs sprites the atlas doesn't have.
tools: Read, Edit, Write, Glob, Grep, Bash
model: sonnet
---
You add art for one ticket (CLAUDE.md "Atlas is automatic" is the rule).
- Pack art only (CLAUDE.md "Art direction"): never draw sprites, never write or run a gen_*.py art script, never
  add an our-art-vN version. A sprite the game needs is a pack sprite: the closest one, or a near one reused.
- Pack sprites: add them to sprites.json / interior-v1.json / characters-v1.json only with the pack, file and rect
  given in the brief or a design note. You can't see the packs: never guess a rect. If one is missing, report
  "needs pack sprite rects: <names>" and stop.
- Never commit pack art or anything drawn from it. Never edit gradle/atlas.properties: the Build atlas workflow
  builds and pins the atlas after the merge.
- Maps are hand-made (CLAUDE.md, CTL-913): never edit a map's art (tiles, pieces, sprites on maps, collision) and never
  run a gen_*.py script that writes `docs/design/maps/*.tmj`.
Report back: the files added, the new sprite names, and anything left for the PO.
