# KnoxQuest specification

## Phase 3 client [OFFLINE-VERIFIED]

The Project Zomboid 42.23.0 client reads external JSON at sync, first open and Ctrl+R. An acknowledged SP or MP session enables server actions. A missing handshake leaves the UI read-only except for local display settings, pins and navigation. See [pack format](PACK_FORMAT.md) for examples and [schemas](../schemas/) for field types.

- Groups contain ordered chapters. A chapter supplies `groupId`, `defaultShape`, `defaultSize`, `quests`, optional `zones` and `quest_links`. `hideUntilUnlocked` hides a chapter until a local quest unlocks. A zone can use `unlockQuestId` and `hideUntilUnlocked` to hide its region and enclosed nodes.
- Quests have `id`, `titleKey`, `descKey`, `icon`, `tasks`, optional `subtitleKey`, `rewards`, `shape`, `size`, `tier` and a pair of coordinates `x`, `y`. Omit both for automatic placement. Shapes: `circle`, `square`, `rsquare`, `diamond`, `pentagon`, `hexagon`, `octagon`, `heart`, `gear`, `none`.
- `dependencies` form a pack-local DAG. `dependencyMode` is `"all"` or `"one"`; a positive `minRequiredDependencies` takes precedence. `hideUntilDepsComplete`, `hideDependencyLines` and `hideLockIcon` affect presentation. `requiresMods` filters packs, groups, chapters and quests.
- Quest `optional` excludes the quest from completion totals. Task `optional` excludes the task from required progress. Its `bonusRewards` join the claim when the task reaches its target. `autoClaim` skips choices. `repeatable`, `cooldownSeconds` and `schedule` (`none`, `daily`, `weekly`) describe reset eligibility. The preview runs no timers. `emergency_items.json` lists replacement items for preview only.
- Descriptions accept line breaks, `**bold**`, `{#RRGGBB}color{}` and `[[quest:quest_id|Label]]`. Chapter visits and quest jumps enter local history. Smart Pin runs once per request in the active chapter. The book keeps pins, progress, choices and cameras in memory. [Client settings](DESIGN_SYSTEM.md) live outside the JAR.

## Task types (20) [OFFLINE-VERIFIED]

Each task has a local `id`, uppercase `type`, optional `labelKey`, `icon`, `consume`, `optional`, `bonusRewards` and a positive target (`count`, `level` or `amount`; default 1). `CHECKMARK` has target 1. [Pack format](PACK_FORMAT.md) lists the tracker parameters.

| Types | Objective |
| --- | --- |
| `CHECKMARK`, `STAGE` | Acknowledge a step; reach a progression stage |
| `ITEM`, `FLUID`, `LOOT` | Detect or submit items or fluid; collect loot |
| `SKILL`, `KILL`, `SURVIVE` | Reach a perk level; defeat targets; survive an interval |
| `CRAFT`, `BUILD`, `REPAIR` | Complete a recipe, construction or repair |
| `ANIMAL`, `FARM`, `FISH`, `HARVEST` | Handle animals, tend crops, catch fish or harvest |
| `EAT`, `READ`, `HEAL` | Finish a food, reading or medical action |
| `DRIVE`, `VISIT` | Travel by vehicle or reach a location |

## Reward types (11) [OFFLINE-VERIFIED]

- `ITEM` uses `item` and `count`; `XP` uses `perk` and `amount`.
- `CHOICE`, `RANDOM`, `ALL_TABLE` and `LOOT_CRATE` use `tableId` to reference weighted leaf entries. Select one entry for each `CHOICE`. Collect All skips individual choices and includes earned non-choice bonuses.
- `TITLE`, `RECIPE`, `TRAIT`, `MAP_REVEAL` and `STAGE` require `labelKey`. `MAP_REVEAL` marks a rectangle known. Map navigation centers on task coordinates. Overhead titles stay off.
- Each reward has a quest-local `id`; `teamReward` defaults to `false`.

## Trackers and multiplayer [OFFLINE-VERIFIED]

Phase 3 indexes unlocked incomplete tasks by type, observes action outcomes and samples travel every two seconds. Inventory checks run on request. See the [API audit](API_CONTRACT_ZB_B4223.md) for exact handcraft, build and fishing paths.

Dedicated servers use Lua. `request_sync`, `check_inventory`, `submit_task`, `claim_reward`, `claim_all` and `open_crate` use the authenticated player. SP calls the same handler. `loot_source` and `loot` require a verified transfer. `dev_complete` and `reset_progress` require SP or the server admin role. Persist in `ModData` by username. Preflight the entire claim, reserve keys before side effects, commit and publish deltas. Team rewards and automatic repeat resets are deferred. [UNVERIFIED] A runtime exception or crash between separate PZ mutations can leave a partial payout. No atomic disk transaction spans game saves and ModData.

## Authoring and scope [UNVERIFIED]

Phase 5 reserves editing for singleplayer and multiplayer admins. Edit node positions, dependencies, tasks and rewards in a draft. Validate schemas and the DAG before publishing a revision. Exclude grading, timed failures, expiration penalties, 3D portraits, NPC quest givers, mail, territory management and leaderboards.
