# CombatZones

Players in combat can't walk, fly, ride, pearl or teleport (/spawn, /warp, /home) into your spawn or arena.
They see a lime glass wall. The wall is visual only, so your builds are never changed.

Works alongside CMI, CombatLogX, PvPManager, DeluxeCombat. Zones are stored separately from WorldGuard.
For Paper 1.20.4+ (Java 17+). Folia is not supported.

## Get the jar
**GitHub:** upload this folder to a new repository (include the hidden `.github` folder), open **Actions**,
open the finished run and download **CombatZones** (a zip holding the jar).
**Or locally:** `mvn package`, then take `target/CombatZones-1.0.0.jar`.

Put the jar in `plugins/` and restart.

## Set up spawn
1. `/cz wand`
2. Left-click one corner, right-click the opposite corner (height doesn't matter).
3. `/cz create spawn`

Repeat for `arena`. Other commands: `/cz pos1`, `pos2`, `list`, `delete <name>`, `reload`.

Permissions: `combatzones.admin` (op), `combatzones.bypass` (nobody by default).

## Notes
- A zone blocks anyone who is in combat, from outside only. If your arena is where people fight,
  don't zone it, or they can't get back in once tagged.
- Keep PvP off in spawn with WorldGuard (`/rg flag spawn pvp deny`).
- If your combat plugin has its own barrier feature, turn it off to avoid two walls.

## Test checklist
Use two non-op accounts: hit each other, then try walking in, `/spawn`, an ender pearl and a boat.
Wait for the timer to end and confirm the wall disappears.
