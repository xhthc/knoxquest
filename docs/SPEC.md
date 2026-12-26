# KnoxQuest specification

## Phase 2.6 client [OFFLINE-VERIFIED]

The Project Zomboid 42.23.0 client reads external JSON on first open and Ctrl+R. The preview supports navigation, task checkmarks, choices and local claims. It changes no inventory, map, XP or server data. See [pack format](PACK_FORMAT.md) for examples and [schemas](../schemas/) for field types.

- Groups contain ordered chapters. A chapter supplies `groupId`, `defaultShape`, `defaultSize`, `quests`, optional `zones` and `quest_links`. `hideUntilUnlocked` hides a chapter until a local quest unlocks. A zone can use `unlockQuestId` and `hideUntilUnlocked` to hide its region and enclosed nodes.
- Quests have `id`, `titleKey`, `descKey`, `icon`, `tasks`, optional `subtitleKey`, `rewards`, `shape`, `size`, `tier` and a pair of coordinates `x`, `y`. Omit both for automatic placement. Shapes: `circle`, `square`, `rsquare`, `diamond`, `pentagon`, `hexagon`, `octagon`, `heart`, `gear`, `none`.
- `dependencies` form a pack-local DAG. `dependencyMode` is `"all"` or `"one"`; a positive `minRequiredDependencies` takes precedence. `hideUntilDepsComplete`, `hideDependencyLines` and `hideLockIcon` affect presentation. `requiresMods` filters packs, groups, chapters and quests.
- Quest `optional` excludes the quest from completion totals. Task `optional` excludes the task from required progress. Its `bonusRewards` join the claim when the task reaches its target. `autoClaim` skips choices. `repeatable`, `cooldownSeconds` and `schedule` (`none`, `daily`, `weekly`) describe reset eligibility. The preview runs no timers. `emergency_items.json` lists replacement items for preview only.
- Descriptions accept line breaks, `**bold**`, `{#RRGGBB}color{}` and `[[quest:quest_id|Label]]`. Chapter visits and quest jumps enter local history. Smart Pin runs once per request in the active chapter. The book keeps pins, progress, choices and cameras in memory. [Client settings](DESIGN_SYSTEM.md) live outside the JAR.

## Task types (20) [OFFLINE-VERIFIED]

Each task has a local `id`, uppercase `type`, optional `labelKey`, `icon`, `consume`, `optional`, `bonusRewards` and a positive target (`count`, `level` or `amount`; default 1). `CHECKMARK` has target 1. The schema accepts tracker parameters. Live tracking is planned [UNVERIFIED].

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
- `CHOICE`, `RANDOM`, `ALL_TABLE` and `LOOT_CRATE` use `tableId` to reference weighted leaf entries. Select one entry for each `CHOICE`. Collect All skips quests with outstanding choice rewards, including earned bonuses.
- `TITLE`, `RECIPE`, `TRAIT`, `MAP_REVEAL` and `STAGE` require `labelKey`. `MAP_REVEAL` represents area discovery. `MAP_PIN` is outside the enum. The map button is a Phase 3 placeholder. Overhead titles remain opt-in [UNVERIFIED].
- Each reward has a quest-local `id`; `teamReward` defaults to `false`.

## Trackers and multiplayer [UNVERIFIED]

Phase 3 will add event-driven trackers, explicit inventory checks and throttled travel sampling. Verify the B42 Handcraft/Build completion callback and fish-caught server event before wiring them. Never scan inventories from `OnPlayerUpdate`.

Phase 4 uses pure Lua on dedicated servers. Proposed intents via `sendClientCommand` / `OnClientCommand`: `requestSync`, `submitTask {questId, taskId}`, `claimReward {questId, rewardId, choiceIndex?}` and `claimAll`. The server validates identity, ownership, prerequisites, inventory, choice bounds and cooldowns. Consume items before completing a task. Roll loot and commit claims atomically. Persist progress in `ModData` by `username` across character deaths. Use a separate team claim key for `teamReward: true`. Only an authorized repeat reset can reopen a claim. Publish deltas to clients.

## Authoring and scope [UNVERIFIED]

Phase 5 reserves editing for singleplayer and multiplayer admins. Edit node positions, dependencies, tasks and rewards in a draft. Validate schemas and the DAG before publishing a revision. Exclude grading, timed failures, expiration penalties, 3D portraits, NPC quest givers, mail, territory management and leaderboards.
