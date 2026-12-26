# External quest packs

## Installation [OFFLINE-VERIFIED]

Place engine packs in `mod/42/media/data/packs/`. Companion mods use their own `42/media/data/knoxquest_packs/`. The shared `theme.json` sits beside the engine's `packs/`. Put engine UI strings in `media/lua/shared/Translate/{EN,RU}/IG_UI.json`. The JAR contains no content or preferences. Ctrl+R reloads client data. Restart the world/server after changing gameplay definitions.

```text
packs/example_pack/
  pack.json
  chapter_groups.json
  chapters/getting_started.json
  reward_tables/tools.json
  reward_tables/starter_crate.json
  emergency_items.json
```

The vanilla example contains 3 groups, 5 chapters, 22 quests, 10 zones and 3 references. Confirm **Last broadcast**, go to **Field medicine**, then check both required steps of **Red kit** in order. Pick a tile in Collect rewards. Hand in two bandages or kill three zombies. The first completed branch closes the other for the team. Either opens **First watch**. The workshop uses a two-of-three threshold. The county roads chapter links back to the tool roll.

## Discovery and filters [OFFLINE-VERIFIED]

`pack.json` declares `id` (directory name), `nameKey`, `author`, `version` (string), `priority` (integer) and optional `requiresMods`. Higher priority comes first; ties sort by ID. Groups and chapters sort by ascending `order`, then ID. Prefix your IDs: each kind (group, chapter, quest, table) must be unique across packs. References stay inside their pack. A failed reload keeps the previous book and reports the error.

Example manifest for a separate, normally disabled demo directory `optional_demo/`:

```json
{"id":"optional_demo","nameKey":"IGUI_Demo_Title","author":"Example","version":"1","priority":10,"requiresMods":["ExampleDependency"]}
```

`ExampleDependency` is a placeholder. Replace it with the exact active mod ID. Every listed ID must be active. A missing requirement skips the pack before reading its content. Groups, chapters and quests can add their own requirements. Unreachable dependents disappear; an alternative branch stays visible if it can meet the original threshold. Links never contribute to totals or store progress. Validate even disabled packs before shipping.

## Authoring [OFFLINE-VERIFIED]

See [manifest](../schemas/pack.schema.json), [groups](../schemas/chapter_group.schema.json), [chapters](../schemas/chapter.schema.json), [tables](../schemas/reward_table.schema.json) and [theme](../schemas/theme.schema.json) for the complete fields and enums. Phase 1 authors must move loose packs into `packs/`, add a manifest, use camelCase fields and uppercase types, replace `rounded_square` with `rsquare`, and move inline choices to a table. Use `dependencyMode: "one"` for the former `one_completed` rule.

- `chapter_groups.json` contains `groups`. A chapter references one `groupId`. Each quest inherits its enclosing `chapterId`, `defaultSize` and `defaultShape`. Supply both `x` and `y` or omit both for automatic placement. One world unit is 108 logical pixels at 100%. `zones` use the top-left origin and positive `w`, `h` in the same units. `quest_links` entries use `questId`, `x`, `y` and must reference another chapter.
- `dependencies` names prerequisites anywhere in the pack. `all` is the default, `one` accepts any completed prerequisite. A positive `minRequiredDependencies` overrides the mode. Both completed and claimed quests unlock children. Optional quests do not count toward chapter completion. A hidden dependency line changes presentation only.
- Tasks have local IDs. Use `labelKey` for a specific instruction, `icon` or `item` for the slot, and a positive integer `count`, `level` or `amount` for the target. `CHECKMARK` confirms a step once. Optional tasks never block required steps.
- Rewards have local IDs and default to `teamReward: false`. `ITEM` needs `item`, `XP` needs `perk` and `amount`. `CHOICE`, `RANDOM`, `ALL_TABLE` and `LOOT_CRATE` reference a `tableId` with nonempty weighted leaf entries. Other reward kinds require `labelKey`. Claim All and `autoClaim` skip choices. Choose one entry per CHOICE before a single claim.
- Without a server handshake, the book allows browsing and pinning only. Ctrl+Shift+D exposes completion and reset in SP and to the authenticated MP admin role. Reset requires solo play outside a team. It clears that username's progress and crate records but preserves emergency timers. Use a disposable save for testing. Run `python scripts/validate_all.py` for the repository or add `--pack-dir PATH` for a standalone pack.

## Phase 2.6 extensions [OFFLINE-VERIFIED]

- `Red kit` demonstrates `**bold**`, `{#F6C868}colored text{}`, a newline and `[[quest:ex_welcome|Last broadcast]]` in the localized `descKey` value. [OFFLINE-VERIFIED] Phase 4.5 draws colored spans in the preset accent for contrast. Do not encode different meanings with different hex values. Use a quest ID from the same pack. Hidden targets cannot be opened.
- An `optional: true` task can include `bonusRewards` with the same format as `rewards`. Keep reward IDs unique throughout the quest. Required steps alone suffice. A later bonus can become claimable without reopening earlier payouts.
- `schedule` defaults to `none`; `daily`, `weekly` or positive `cooldownSeconds` imply `repeatable`. The radio quest in `roads.json` displays a daily schedule and 86,400 seconds. No penalties apply.
- `hideUntilUnlocked` on a chapter waits for any local quest to unlock. In a zone, `unlockQuestId` names a quest in the same pack. By default the zone and local nodes whose centers lie inside it stay hidden until that quest completes. Set `hideUntilUnlocked: false` to keep the zone visible. Put the unlocking quest outside the hidden region. Mixed automatic coordinates and explicit zones produce a reload warning; review placement before publishing.
- Optional [emergency_items.json](../schemas/emergency_items.schema.json) contains `items` with pack-local `id`, `labelKey`, `item`, optional positive `count` and positive `cooldownSeconds`. The emergency action on the right shows replacement items and delays. The server checks the pack and item IDs and reserves a per-username cooldown before delivery.

## Canvas and progression [OFFLINE-VERIFIED]

- Add `titleColor: "#RRGGBB"` to a group or chapter. The book adjusts contrast separately on each surface. The chapter's `autofocusQuestId` must name a local quest. The first visit centers on it when visible; later visits restore the camera.
- Define `nodePresets` in `pack.json` or a chapter. For example, `{"hub":{"shape":"hexagon","size":2,"iconScale":0.68}}`. A chapter replaces a same-named pack preset. Reference it with `"nodePreset":"hub"`. Quest values override preset fields. `size` accepts 0.75–2.5. An explicit size replaces the tier multiplier. `iconScale` is a fraction of the diameter (0.3–1, default 0.68). See [Day zero](../mod/42/media/data/packs/example_pack/chapters/getting_started.json).
- A chapter `canvasLabels` entry looks like `{"id":"base","textKey":"Base_Title","x":0,"y":-2,"color":"#94D2A0","scale":1.2,"lockPosition":true}`. Coordinates specify the center. Scale accepts 0.5–3. `lockPosition` reserves a placement constraint for the editor. Without `clickQuestId` a label passes input to the graph. A target must belong to the same pack and be visible.
- `hideDependencyLines` hides incoming edges and `hideDependentLines` hides outgoing edges until either endpoint is hovered. Both endpoints must be visible. Choose Chevrons in Settings to see direction on Day zero. Theme palettes can override `dependencyRequiresColor` and `dependencyRequiredForColor`. Quests accept unique `tags` such as `["combat"]`. Ctrl+F accepts `#combat`. The first matching `theme.json` `tagColors` entry in quest order colors the available label.
- `sequentialTasks: true` reveals steps through the first unfinished required task. A quest can override the chapter with `false`. The server rejects early submissions before consuming items. Optional steps can be completed later. A single event cannot advance two required steps of a sequence.
- Put `maxCompletableDependents: 1` on a parent to allow one completed direct child. The limit accepts integers from 1 to 2147483647. Alternative dependencies still occupy a slot. Incomplete siblings become `EXCLUDED` and leave the chapter total. Set `hideExcludedDependents: true` on the parent to hide them. Use `dependencyMode: "one"` where the branches meet so either path works. A team join cannot create or increase an excess. Existing completions from older packs remain valid. A repeating child releases its slot when its cycle expires. A parent reset alone does not. A shared `STAGE` belongs to the group, including members who later leave.

## Phase 3 companion mods [OFFLINE-VERIFIED]

Use `<modDir>/42/media/data/knoxquest_packs/<pack_id>/pack.json` and the same relative structure as above. Activate the content mod on both sides. No engine edits are needed. Java enumerates folders under each active version root. B42 Lua only lists filenames. To load every pack before the first player connects, include `knoxquest_packs/index.json` with `{"packs":["north_story","north_bonus"]}`. A single directory matching the lowercase mod ID works without an index. The engine includes `packs/index.json`.

For other folder names, the client reports `modId:pack_id;` hints with `request_sync`. The server accepts up to 4,096 characters, checks up to 32 unknown IDs per probe, restricts each to 128 lowercase ASCII letters, digits or underscores and reads only its own active mods. The hints cannot provide quests, paths or reward data. Use an index for large collections. The index is a startup list, not an access control list. Remove disabled packs or use `requiresMods`.

Optional `<pack_id>/lang/EN.json` and `lang/RU.json` are dictionaries such as `{"Story_Title":"The ridge"}`. Keys are scoped by pack, including chapter titles, zones, tasks and table entries. Resolution order: requested pack locale, pack EN, engine translations, PZ Translator, key. Put a complete fallback in EN. Links must stay within the pack.

## Live task and reward fields [OFFLINE-VERIFIED]

| Type | Parameters and completion rule |
| --- | --- |
| `CHECKMARK`, `ITEM`, `FLUID` | Check once, match `item` by full type, or match a pure `fluid` type such as `Water` in litres. Optional `item` restricts fluid containers. Opening the book or quest checks counts. `consume:true` requires explicit Submit. The server checks the whole amount before removal. Nonempty bags cannot be consumed. |
| `SKILL`, `KILL`, `SURVIVE`, `STAGE` | `perk` and `level`; player-attributed zombie deaths; `count` elapsed hours (`unit:"days"` for days); `stage` flag. |
| `CRAFT`, `BUILD`, `REPAIR` | Optional `target`: recipe name, entity script name or `BARRICADE`, `GENERATOR`. Examples: `SawLogs`, `Wood_Crate_Lvl1`. Repair requires a condition increase. |
| `ANIMAL` | `action`: `KILL`, `BUTCHER`, `PET`, `MILK`, `SHEAR`, `FEED`. Optional `animalType`. |
| `EAT`, `READ`, `HEAL`, `FISH`, `LOOT` | Optional full `item`. Healing accepts `action` `BANDAGE`, `DISINFECT` or `STITCH`. Fishing counts fish picked up with a rod. Loot checks a nearby source and subsequent ownership, once per item ID. |
| `FARM`, `HARVEST` | Optional crop `target`. Farming accepts `action` `SEED` or `WATER`. |
| `DRIVE`, `VISIT` | Driver distance in world squares (`count`); visit a radius around `x`,`y` with optional `z`. A coordinate pair enables the map button for either type. |

`ITEM` grants `count` instances. Vanilla overflow drops at the player. `XP` uses base `amount` with multipliers disabled and game caps intact. `CHOICE` uses a one-based wire index. `RANDOM` and `LOOT_CRATE` roll `rolls` times with replacement; `ALL_TABLE` grants each entry once. A crate defaults to `KnoxQuest.LootCrate`; optional `item` selects a different physical type. Right-click it in the recipient's inventory. The server checks its persisted ID, item type, table and owner before opening.

For a filled container use `{"id":"drink","type":"ITEM","item":"Base.WaterBottle","fluid":"Water","fluidAmount":0.5}`. The server replaces the new item's randomized contents before delivery. `fluidAmount` is litres per item and defaults to full capacity. An unknown fluid, incompatible container or overfill fails preflight.

Use `recipe` for `RECIPE`, a resource ID in `trait` for `TRAIT`, `title` for `TITLE`, `stage` for `STAGE`, and center `x`,`y` plus positive `w`,`h` for `MAP_REVEAL`. Select unlocked titles in Teams. Overhead titles stay off. Invalid grants fail preflight. If a PZ call throws during a grant, reserved claims stay blocked for manual review.

## Phase 4 distribution and timers [OFFLINE-VERIFIED]

- Joining combines each task's highest count, completed quests and stages. A player keeps personal claims when leaving, changing teams or rejoining. Unfinished repeatable tasks stay with the team, or with the owner on disband. For an all-optional task list, one task must reach its target. Partial counts alone cannot complete it.
- Each reward pays once per username by default. Set `teamReward: true` on the quest reward to give it to the first claimant for the team. This also applies to choices and crates. Keep quest and reward IDs stable. Leaving does not create another copy of an unclaimed team reward. When the owner disbands the team, the owner retains redemption rights.
- `daily` and `weekly` mean rolling 24-hour and 7-day intervals. The server uses the longer of that interval and `cooldownSeconds`. With only `repeatable: true`, the minimum is one second. Completion starts the timer; claiming extends it. At expiry the current completion resets, including unclaimed rewards. The next cycle requires fresh progress. See [ADR-010](DECISIONS.md#adr-010-team-membership-claims-and-cooldowns-offline-verified).
- For repeatable `SKILL`, `STAGE`, `SURVIVE` and `VISIT` tasks, press Check each cycle. The server reads the current condition. Passive refresh alone cannot trigger another payout. A reset affects only the expired quest. For A → B → C, a completed B still satisfies C after A resets.
- For `ITEM` and `EAT`, `items` lists other full types that count toward the same target as `item`. `BUILD` accepts `targets` as case-insensitive script-name fragments. `DRIVE` with `action: "ARRIVE"` requires a moving driver inside the `x`, `y`, `radius` area. `KILL` accepts `target: "CRAWLER"`. For event counts such as `KILL` and `LOOT`, `window: "20-4"` means 20:00 inclusive to 04:00 exclusive in game time.
- `FARM` also supports `PLOW`, `FERTILIZE` and `CURE` with a change in plant state. `COMPOST` counts distinct items transferred from the player's inventory into a nearby compost bin. A second deposit of the same item gives no additional credit.

[UNVERIFIED] Test SP first. Dedicated servers need the same mod data and Lua in their active `Mods` list. Only UI clients require ZombieBuddy. Validate network delivery, saves and reloads in a disposable MP world before rollout.
