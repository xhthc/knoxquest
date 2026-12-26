# KnoxQuest Specification (MVP to v1)

## 1. Product Vision

**KnoxQuest** is a graph-based progression and survival guide engine for **Project Zomboid Build 42.23.0+** (Singleplayer & Multiplayer). Players open a clean zoomable/pannable node canvas, track chapters and dependencies, submit/complete tasks, and claim rewards. Pack authors ship pure JSON quest packs with zero Java compilation.

## 2. Core Data Model [OFFLINE-VERIFIED]

- **Chapter Groups:** Top-level tabs/folders grouping related chapters (`chapter_groups.json`).
- **Chapters:** Ordered collections of quest nodes placed on a 2D coordinate grid `(x, y)` with directed acyclic dependencies (`chapters/<id>.json`).
- **Quests (Nodes):**
  - `id`, `titleKey`, `descKey`, optional `subtitleKey`, `icon` (vanilla/mod item fullType), `shape`, `size`, optional `x`, `y`.
  - `dependencies`: prerequisite quest IDs; `dependencyMode`: `all` (default) or `one`. See [pack format](PACK_FORMAT.md) for thresholds, filtering, zones and cross-chapter links. The schemas define the Phase 2 enums. Gameplay tracking and grants below are planned [UNVERIFIED].
  - `repeatable`: boolean (default `false`).
  - `teamReward`: boolean on each reward (default `false`).
  - `optional`: boolean (default `false`, excluded from chapter 100% completion if true).
- **Reward Tables (`reward_tables/<id>.json`):** Weighted loot tables backing Loot Crates.

## 3. Supported Task Types (v1)

| Type | Semantics | Tracking Path |
| --- | --- | --- |
| `item` | Hold (`consume: false`) or turn in (`consume: true`) item(s) / OR-list (`items`) | On-demand check / explicit `submit` intent (NEVER `OnPlayerUpdate` scan) |
| `fluid` | Deliver/hold specified fluid + amount in a `FluidContainer` | On-demand / explicit `submit` intent via B42 `FluidContainer` API |
| `kill` | Kill zombies (`ANY` or filtered target) | Event-driven (`OnZombieDead`) |
| `skill` | Reach target perk level (`perk`, `level`) | Event-driven (`AddXP` + login sync) |
| `craft` | Complete craft recipes (`ANY` or recipe/tag) | Craft completion hook |
| `build` | Build world objects (`ANY` or target filter) | Build completion hook |
| `animal` | Animal actions (`KILL`, `BUTCHER`, `PET`, `MILK`, `SHEAR`, `FEED`) | B42 animal action / `IsoAnimal` hooks |
| `repair` | Repair target (e.g. `GENERATOR`) | Timed action / `IsoGenerator` hook |
| `eat` | Eat food items (`ANY` or item filter) | Timed action completion (`ISEatFoodAction`) |
| `read` | Read books/magazines (`ANY` or item filter) | Timed action completion (`ISReadABook`) |
| `heal` | Apply medical treatment (self/teammate) | Timed action completion (`ISApplyBandage` / `ISDisinfect` / `ISStitch`) |
| `fish` | Catch fish | Fishing completion hook |
| `farm` | Plant/water crops | Farming timed action completion |
| `harvest` | Harvest crops | `ISHarvestPlantAction` completion |
| `drive` | Enter/drive vehicle distance or time | Vehicle hooks (`OnEnterVehicle` / throttled distance accumulator) |
| `visit` | Visit map coordinates `(x, y, radius)` | Low-frequency grid check (e.g. `EveryOneMinute`) |
| `checkmark` | Manual read/acknowledge checkbox | Explicit client `submit` intent |

## 4. Supported Reward Types (v1)

- `item`: Grant `item` (`count`) into player inventory (or drop safely at feet if full/overweight guard triggered).
- `xp`: Award `perk` XP (`amount`).
- `choice`: Player picks exactly 1 option from `choices[]`; server validates choice index and marks claimed atomically.
- `loot_crate`: Rolls `reward_tables/<table_id>.json` (or grants a physical crate item that rolls on open — server-rolled to prevent client RNG manipulation).
- `title`: Unlocks a cosmetic survivor title. **Overhead `TITLE` rendering is OFF by default** and strictly opt-in per client setting.
- `map_reveal`: Reveals a rectangular/cell area on the player's World Map (`WorldMapVisited`).
- `map_pin`: Places a map symbol/annotation (`WorldMapSymbolsV2`) for points of interest.

## 5. Multiplayer Protocol & Persistence

- **Intent-based client -> server commands (`sendClientCommand` -> `OnClientCommand`):**
  - `request_sync`: Client requests current progress snapshot on join/open.
  - `submit_task`: `{ quest_id, task_id }` — server verifies task eligibility (inventory/fluid/checkmark) and updates state.
  - `claim_reward`: `{ quest_id, reward_id, choice_index? }` — server verifies quest completed, reward unclaimed, grants reward atomically, marks claimed, pushes delta.
  - `claim_all`: Server iterates claimable non-choice rewards for the player atomically.
  - `toggle_pin`: Client UI pin state (client-local or synced preference).
  - `draft_save` / `draft_publish` (Admin / Edit Mode only): Server verifies admin/SP authority before saving draft or promoting `draft -> publish`.
- **Persistence Key:** Player progression is stored in server `ModData` keyed by **`username`** (`player:getUsername()`), surviving character death/recreation unless explicitly reset by admin.
- **Anti-Dupe Invariants:**
  - Claim state transitions are strictly monotonic (`unclaimed -> claimed`, unless `repeatable` with server-enforced cooldown/reset).
  - `team_reward=false` by default prevents duplicate teamwide payouts; when `team_reward=true`, team claim state is tracked separately per team ID.
  - Consumed items (`consume: true`) are removed server-side **before** marking task complete.

## 6. Edit Mode (`draft -> publish`)

- Available to Singleplayer users and Multiplayer Admins only.
- Drag nodes on canvas, edit coordinates `(x, y)`, add/remove dependency edges, edit task/reward properties, and preview layout live.
- Changes save to a **draft** JSON buffer first (`draft`), run DAG/schema validation, and only become active for players on explicit **`publish`** (broadcasting a pack reload version bump to clients).

## 7. Explicit Non-Goals (Out of Scope)

To prevent bloat and maintain crisp focus, KnoxQuest will **NOT** implement:
- S / A / B / C quest grading or Hunter Rank systems
- Fail conditions, timed failure penalties, or quest expiration timers
- 3D character portraits or live animated avatars in the quest window
- A-Life / NPC quest giver frameworks
- In-game mail systems
- Factions / guild territory management
- Global leaderboards or competitive scoring ladders
