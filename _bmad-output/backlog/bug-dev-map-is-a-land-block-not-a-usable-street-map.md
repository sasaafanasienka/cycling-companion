---
id: 5
type: bug
title: "Dev map is a land block, not a usable street map"
parent: backlog
invariants: [INV-16]
context: [AGENTS.md, _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md, _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s01-map-band-renderer-and-network.md, companion/src/main/kotlin/com/velocompanion/companion/map/MapStyleSource.kt, companion/src/test/kotlin/com/velocompanion/companion/map/MapStyleConfigTest.kt]
after: []
refined: false
hitl: true
risk: high
---

# Dev map is a land block, not a usable street map

## Description

On the two-phone stand (2026-12-27) the current debug build renders the MapLibre demo style, which at ride zoom 17 is a plain land surface with the puck, line and attribution; there are no street tiles, labels or navigation context, so the rider sees a useless block. The dev style is hard-coded to the public MapLibre demo style and production still has no chosen provider/licence/key (F-1 open). Make the dev map street-level (without a committed key) and keep production on the keyed style URL from local.properties; or record an owner-approved provider/key.

## Requirements

Verify: On two real phones the current debug build shows street-level vector tiles and labels at the ride zoom with correct attribution, fills the tile cache, keeps the no-map/NoKey states, and carries no map data in :protocol. The dev style has no key in source/git; production still requires the keyed style URL. The F-1 provider/licence/key decision is recorded with the fix or explicitly parked by the owner.

## References

- parent — _bmad-output/backlog/backlog.md

## Notes

- Owner report 2026-12-27 after the real two-phone run: the companion map was only a block with a dot, no tiles at all; В«С‚Р°РєР°СЏ РєР°СЂС‚Р° ... РЅРµ РЅСѓР¶РЅР° РїСЂРёРјРµСЂРЅРѕ РЅРёРєРѕРјСѓ. С‚Р°Рє С‡С‚Рѕ СЌС‚Рѕ РЅР°РґРѕ РґРѕРґРµР»Р°С‚СЊВ». The dev style is the MapLibre demo country outline (E03-REQ-08); the real provider/key/limits (F-1) are still open.
