# KnoxQuest specification

## Phase 5 client [OFFLINE-VERIFIED]

The Project Zomboid 42.23.0 client reads external JSON at sync, first open and Ctrl+R. An acknowledged SP or MP session enables server actions. A missing handshake leaves the UI read-only except for local display settings, pins and navigation. See [pack format](PACK_FORMAT.md) for examples and [schemas](../schemas/) for field types.

- [OFFLINE-VERIFIED] With no player and no MP client, the book allows browsing and editing local files. Turning off `allowInMainMenu` closes it there and blocks the toggle until a world is active. Preserve the separate SP and MP notices inside a world.
- [OFFLINE-VERIFIED] `lang: "AUTO"` follows the game. A saved manual override survives upgrades. Use a pack's `defaultLanguage`, English and then the first available translation when the active code lacks a key. Search all loaded languages. Shift, Edit Mode or diagnostics reveals item and distribution IDs.
- [OFFLINE-VERIFIED] New profiles use Tactile Dark (`ftb_tactile`) with `bezier` edges. Settings also offers Obsidian (`knox_native`), Field Manual and Tactical Slate. Keep saved preset IDs and edge choices, including the [Phase 4.5 migration rules](DECISIONS.md#adr-011-book-typography-and-preset-migration-offline-verified).

- Groups contain ordered chapters. A chapter supplies `groupId`, `defaultShape`, `defaultSize`, `quests`, optional `zones` and `quest_links`. `hideUntilUnlocked` hides a chapter until a local quest unlocks. A zone can use `unlockQuestId` and `hideUntilUnlocked` to hide its region and enclosed nodes.
- Quests have `id`, `titleKey`, `descKey`, `icon`, `tasks`, optional `subtitleKey`, `rewards`, `shape`, `size`, `tier` and a pair of coordinates `x`, `y`. Omit both for automatic placement. Shapes: `circle`, `square`, `rsquare`, `diamond`, `pentagon`, `hexagon`, `octagon`, `heart`, `gear`, `none`.
- `dependencies` form a pack-local DAG. `dependencyMode` is `"all"` or `"one"`; a positive `minRequiredDependencies` takes precedence. `hideUntilDepsComplete`, `hideDependencyLines` and `hideLockIcon` affect presentation. `requiresMods` filters packs, groups, chapters and quests.
- Quest `optional` excludes the quest from completion totals. Optional tasks can earn `bonusRewards`. If all tasks are optional, at least one must reach its target. `autoClaim` skips choices. The preview runs no timers and cannot issue items.
- Descriptions accept line breaks, `**bold**`, `{#RRGGBB}color{}` and `[[quest:quest_id|Label]]`. [OFFLINE-VERIFIED] Phase 4.5 retains the RGB value in parsed spans and draws emphasis in the preset accent to keep it readable on both dark and parchment panels. Chapter visits and quest jumps enter local history. Smart Pin runs once per request in the active chapter. The book keeps pins, progress, choices and cameras in memory. [Client settings](DESIGN_SYSTEM.md) live outside the JAR.

- The chapter list and action rail flank a full-height canvas. The gift lists outstanding rewards in the current chapter or across visible packs. A single claim can select an individual choice without resolving other groups. Both bulk actions skip choices. Ctrl+F includes descriptions, item types, quest IDs and tags. `#tag` selects an exact tag. Hidden chapters never contribute targets to side lists, graph references or search during play.
- A chapter or quest can require `sequentialTasks`. Each unfinished required task hides and blocks subsequent tasks. A quest's explicit setting overrides the chapter. `maxCompletableDependents` caps completed direct children. The server blocks excluded branches, and the client removes them from required totals. A parent can hide them. A chapter completion banner requires a transition from incomplete to complete. Optional completions do not repeat it.

## Task types (20) [OFFLINE-VERIFIED]

Each task has a local `id`, uppercase `type`, optional `labelKey`, `hintKey`, `icon`, `consume`, `optional`, `bonusRewards` and a positive target (`count`, `level` or `amount`; default 1). `CHECKMARK` has target 1. [Pack format](PACK_FORMAT.md) lists the tracker parameters.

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
- All rewards and table entries accept optional `labelKey` and `hintKey`. `TITLE`, `RECIPE`, `TRAIT` and `STAGE` still require their respective IDs. `MAP_REVEAL` marks a rectangle known. Map navigation centers on task coordinates. Overhead titles stay off.
- Each reward has a quest-local `id`; `teamReward` defaults to `false`.

## Item inspector [OFFLINE-VERIFIED]

Show the game name for an unlabeled item, targeted recipe, build, fluid or skill. Include the number of alternate item types, litres or level as applicable. Preserve explicit instructions. Untargeted craft and build objectives keep their action text.

The first item hover requests both loot and a session index of loaded `CraftRecipe` and legacy `Recipe` definitions. The Lua UI thread snapshots the script collections as plain Java data. Use the actual mapper patterns for each direction, retaining common tools, alternative counts, drainable uses and attached fluids. Exclude wildcard inputs with `OnTest` from unconditional uses. Skip malformed recipes individually and expose totals in diagnostics. A missing recipe selects **Where to find**. Inspecting an item never submits a task or claims a reward.

Java queues up to 64 loot requests at a time and dispatches at most one every 100 ms. Lua waits for all three distribution tables and retries errors. Only a completed search can cache an empty result. Sum positive weights per source and full type, including junk. Room references do not multiply a weight. Show up to ten rows by weight then key, reserving the first row for eligible generator floor locations. See [the B42 audit](API_CONTRACT_ZB_B4223.md#11-phase-55-item-inspection-offline-verified).

[UNVERIFIED] A server can customize loot beyond what the client sees. Inspecting script definitions cannot predict map placement, random rolls or scripted events.

## Trackers and multiplayer [OFFLINE-VERIFIED]

Clients install only catalogs that resolve every announced disk pack. Until then keep the previous book, block gameplay commands and allow an authorized editor to export, retry or discard a draft. Reset the two per-recipient `deltaSeq` counters on each snapshot. One stream carries progress and team changes; the other controls transfer tracking. See [the protocol](API_CONTRACT_ZB_B4223.md#14-version-101-offline-verified).

Phase 3 indexes unlocked incomplete tasks by type, observes action outcomes and samples travel every two seconds. Inventory checks run on request. See the [API audit](API_CONTRACT_ZB_B4223.md) for exact handcraft, build and fishing paths.

[OFFLINE-VERIFIED] `claim_chapter` carries a `questId` from the selected chapter. The server resolves chapter membership from its own definitions, rejects unknown IDs and runs the same batch checks and reservations as `claim_all`. Both commands share a rate limit. Disconnect clears pins and camera positions. A same-session reload keeps the camera and surviving visible pins.

Dedicated servers use Lua. `request_sync`, `check_inventory`, `submit_task`, `claim_reward`, `claim_all` and `open_crate` use the authenticated player. SP calls the same handler. `loot_source` and `loot` require a verified transfer. `dev_complete` and `reset_progress` require SP or the server admin role. Reset applies only to solo quest progress and does not reset emergency cooldowns. Preflight the entire claim, reserve keys before side effects, commit and publish deltas. [UNVERIFIED] A runtime exception or crash between separate PZ mutations can leave a partial payout. No atomic disk transaction spans game saves and ModData.

## Teams, profiles and timers [OFFLINE-VERIFIED]

- The Teams button opens the roster and title selector. `team_create` and `team_rename` take `name` (1–64 characters, no control characters). Only the owner can rename, set `team_color` (`color` as `#RRGGBB`), `team_invite` a known `target` username, `team_kick` a member or `team_invite_safehouse`. The last action invites the sender's safehouse owner and members, excluding existing teammates. It does nothing in SP or without a matching safehouse.
- `team_accept` and `team_decline` take the inviting `teamId`. Only the invited username can respond. Leave the current team before accepting another invitation. `team_leave` by the owner disbands the team. Members keep permanent quest progress, completions, stages and claim history, including when offline. Unfinished repeatable tasks and unclaimed team rewards stay with the team, or with the owner on disband.
- A quest reward normally pays each username once per cycle, including choices and physical crates. With `teamReward: true` the first successful claimant receives it for the group. A solo player counts as a group of one. `select_title` accepts a personal unlock ID in `title`, or an empty string to clear it. Titles appear only in the book.
- Positive `cooldownSeconds`, `schedule: daily` or `schedule: weekly` imply repeatability. Use the longer of the cooldown and a rolling 24-hour or 7-day interval. `none` adds no delay. An explicit `repeatable: true` without a delay has a one-second minimum. The window starts at completion and extends on payout. At expiry the quest needs fresh progress before another claim. Other quests, stages and titles persist.
- Repeatable level, stage, survival and visit tasks require an explicit Check each cycle. The server checks its own values. Both loaders use direct parent completions for prerequisites, including when a more distant ancestor resets. Missing shared claim history blocks access to a saved team.
- The right rail lists emergency items when a pack supplies `emergency_items.json`. `claim_emergency_item` accepts only `packId` and `itemId` as selectors. The server chooses item type, quantity and cooldown. Timers belong to the username. The client counts down from server seconds; reaching zero never authorizes a grant.
- `request_sync.suppressAllAutoclaim` and `suppress_autoclaim.enabled` accept booleans for the sender. A shared `STAGE` updates the entire team's stage set once. A join that would overfill any branch limit leaves the invitation and both histories intact. [ADR-012](DECISIONS.md) defines reset and merge behavior.

[UNVERIFIED] Validate the Teams modal, long localized names, timer display, native deliveries and save/reconnect behavior in SP and MP. See [ADR-010](DECISIONS.md#adr-010-team-membership-claims-and-cooldowns-offline-verified).

## Authoring [OFFLINE-VERIFIED]

Use a single editing language across the open properties window. Show completion as text and the English source under translated fields. Adding a language and editing several translations before Apply creates one undo step. Validate language codes before using them in paths or accepting published documents. Preserve all dictionaries through draft, export, undo and redo.

In a world the pencil requires `canEdit`. SP and authenticated admins can grant or revoke Questmaster by username. Editors can inspect progress, request activity history, validate and edit the active pack. The inspector stages a change until Apply. The canvas groups each drag, paste, deletion or inventory import into one history step. Keep 100 undo steps. Deletion removes incoming dependencies, links, focus and zone targets. A copy has a new quest ID. A link reuses the original quest and its progress in another chapter.

[OFFLINE-VERIFIED] The menu editor disables coordinates, inventory, test progress, publication, logs and role actions. New packs start with one chapter and a checkmark. Share data as a portable ZIP, a standalone companion ZIP or a KXQ1 code. Preserve dynamic language dictionaries. ZIP limits are 256 entries, 16 MiB total and 2 MiB per entry. KXQ1 can contain up to 512 KiB of decompressed JSON. See [ADR-016](DECISIONS.md) and [the starter mod](../templates/starter_pack_mod/README.md).

In SP, save validates the draft, writes the local pack and requests a Lua reload. In MP, save sends a bounded draft to the server. Publishing requires the saved draft token and base revision. Only a published definition belongs in another player's book. Reload published packs on reconnect. Keep editor access independent of full admin permissions. See [ADR-013](DECISIONS.md) and [authoring controls](PACK_FORMAT.md).

[UNVERIFIED] Check native player reads, SP pause and save, MP packet delivery and world persistence in game. Grading, timed failures, expiration penalties, 3D portraits, NPC quest givers, mail, territory management and leaderboards remain outside scope.
