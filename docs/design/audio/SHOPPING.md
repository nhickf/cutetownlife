# Audio shopping list (D-1703)

No music or sound packs are on Drive (searched 2026-12-01), so every cue in [cues.json](cues.json) needs a source.
What to buy, by the cue groups. Nhick buys; the PO never does. Bought packs are handled like the art packs: the raw
packs live only on Drive and in the private assets repo, never in this repo or anywhere public.

## Licence: must have

- Commercial use in a sold or ad-supported game, on Android, iOS and desktop.
- Files may be shipped inside the app (converted to OGG), not as a separate download.
- Attribution in the credits is fine (the About / Licences screen can list it); no per-store or per-copy fees.
- Changes allowed (cutting loops, EQ for the indoor muffle, pitch variants).

## What to get

| Need | Cues | Amount | Notes |
|---|---|---|---|
| A cozy acoustic music pack (ukulele, marimba, guitar, light percussion), loopable | `music/season-*`, `music/interior-*`, `music/title`, `music/market-morning`, `music/fishing` | 10–14 loops of 1–3 min | Same composer for all, so the seasons feel like one game; quieter "evening" mixes or stems if offered |
| Event and mood tracks | `music/storm`, `music/cave`, `music/quarry`, `music/night-summary`, `music/festival*` | 6 loops | A festive one with bells for the Christmas Festival |
| Short jingles | `stinger/*` | 7 one-shots, 1–3 s | Often in the same music pack ("level up", "success", "warning") |
| UI sounds | `sfx/ui/*` | 9 | Soft clicks and pops; a "pixel/cozy UI" pack |
| Farm, animals, tools | `sfx/tool/*`, `sfx/farm/*`, `sfx/animal/*`, `sfx/step/*`, `sfx/door/*` | ~25 with variants | Footsteps on grass, wood and stone |
| Fishing and mining | `sfx/fish/*`, `sfx/mine/*`, `sfx/forge/*` | ~15 | Pickaxe on rock, splashes, a reel |
| Money and the stall | `sfx/coin/*`, `sfx/stall/*` | 6 | Coins small and big, a register |
| Ambience loops | `amb/*` | 9 loops of 30–90 s | Tropical birds and geckos at night fit the village; rain, heavy wind, river, sea, crowd, cave drips, kitchen |

Until packs arrive the game stays silent (Settings shows no Sound tab, D-207 decision); the audio engine ticket can
be built with silent placeholders.
