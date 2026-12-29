# External quest packs

## Installation [OFFLINE-VERIFIED]

Place engine packs in `mod/42/media/data/packs/`. Companion mods use their own `42/media/data/knoxquest_packs/`. The shared `theme.json` sits beside the engine's `packs/`. Put engine UI strings in `media/lua/shared/Translate/<CODE>/IG_UI.json`. The JAR contains no content or preferences. Ctrl+R reloads client data. Use the editor to apply gameplay changes during a session.

```text
packs/vanilla_b42/
  pack.json
  chapter_groups.json
  chapters/v_day_one.json
  reward_tables/tools_crate.json
  reward_tables/starter_crate.json
  emergency_items.json
  lang/EN.json
  lang/RU.json
```

`vanilla_b42` contains 97 quests in 12 chapters and six groups. It uses all 20 task types and 10 reward types. The 22-quest demonstration and its translations live only in [`tests/packs/example_pack`](../tests/packs/example_pack). Java, Kahlua and Python use that fixture for regression tests. Do not copy it alongside the survival guide: both define `starter_crate`.

Phase 5.2 changes six guide crate payouts to direct `RANDOM` grants. Reward IDs and weighted tables are unchanged, so previous claims stay claimed and crates already issued by those tables can still be opened. Keep a crate's pack, mod and table ID stable across updates. A crate with no saved origin or with a missing table stays where it is.

## Local packs and transfers [OFFLINE-VERIFIED]

Press F9 in the main menu. Click the pencil, then **+ New Pack**, or open **Settings → Pack manager**. Supply an ID (`[a-z0-9_]{1,64}`), a title and an author. Choose whether to hide `vanilla_b42`. The editor opens the first chapter. Edit the checkmark quest or start with the [seven-quest companion template](../templates/starter_pack_mod/README.md).

User files live under `<cache>/Lua/KnoxQuest/packs/`. For a manual server installation, extract the portable archive there after reviewing the data. Add its folder name to `index.json` at that level, for example `{"packs":["river_watch","camp"]}`. Copy the same folders and index to clients for unpublished packs. Match case exactly. Keep the corresponding `mod_storage/knoxquest/KnoxQuest/packs/` tree absent. The [game storage API](API_CONTRACT_ZB_B4223.md#13-user-files-on-b42230-offline-verified) checks that location first. Java reports a conflict if it exists. Each process uses its own cache directory.

**Ctrl+S** in the menu reloads local data immediately. It can update a user pack or writable local development mod. To edit the built-in guide or a Workshop pack, choose **Save a copy as a user pack** or **Export pack (.zip)**. A copy receives new group, chapter, quest and table IDs, including updated dependencies and links. Keep the original IDs if the new version must reuse existing progress. Loading a world closes the offline editor. Save your changes first.

Open **Import / Export** in Settings or the editor’s More menu:

1. Export a portable ZIP (`<id>/pack.json` and related JSON) or a standalone ZIP (`KQ_<id>/42/mod.info`, companion index and pack). The book copies the path under `<cache>/KnoxQuest/exports/` to the clipboard. To install the standalone mod, extract the mod folder into `Zomboid/mods/` and enable it with KnoxQuest.
2. Put an archive into `<cache>/KnoxQuest/imports/`, click Reload and import it. The importer accepts one pack, ignores only the standalone wrapper metadata and rebuilds files from validated JSON. If a mod owns the ID, enter a new ID or cancel. For an existing user pack you can also overwrite it with a `.bak` backup. The server validates each draft and publication, including new IDs.
3. Right-click a chapter or quest in Edit Mode and choose **Copy code (KXQ1)**. Paste the code in Import / Export. A quest goes into the current chapter, a chapter into the current group. Codes include referenced reward tables and translations from all dictionaries. Links and prerequisites outside the shared selection are detached. IDs and translated keys are remapped on paste. Ctrl+Z reverses the paste. Raw chapter or quest JSON can use existing references in the target pack.

[OFFLINE-VERIFIED] Copying a single quest includes its effective `sequentialTasks` setting, even when inherited from its chapter. The editor moves an overlapping paste to a free grid point. A `KXQ1:` export can use up to 60 KiB of ASCII including the prefix, subject to available LWJGL stack space. Use ZIP for larger exports. Existing longer codes still import within the decoder limits. Where the item or skill catalog is unavailable, type the full ID in the field.

[OFFLINE-VERIFIED] The ZIP reader compares local entries with the central directory, rejects traversal, duplicate names and unexpected files, and counts actual decompressed bytes. Limits: 256 entries, 2 MiB per entry, 16 MiB total, 20 MiB for the archive itself. Each translation can occupy up to 65,536 UTF-16 units. Clipboard codes use `KXQ1:` plus Base64 of one gzip member with no optional header fields. The JSON carries version 1 and CRC32 over the compact sorted payload before adding `crc32`. KXQ1 import and export cap decompressed JSON at 512 KiB. Pasted plain JSON and incoming clipboard text each have a 256 KiB limit. Review reward definitions and hand-ins before publishing another author’s data.

In the menu and SP, both formats install as user packs. In SP, wait for the local server to accept the import. Rejection restores the previous index and directory. A rejected directory can remain under a `.rejected-*.bak` name for recovery.

In MP, creating or importing a pack as an admin saves a private copy under `<cache>/KnoxQuest/drafts/`. Reconnecting leaves the original gameplay files in place. Press **Ctrl+S** to save the draft on the server, then publish it to update the world. A Questmaster can edit existing packs. A local `replacesPacks` rule cannot hide the server guide before the server admits that pack.

To reopen your own unpublished server draft as an admin, open **Settings > Pack manager**, enter the pack ID and click **Load draft**. The editor validates the reply and keeps it separate from the active book. The local creation copy may predate your last server save. If the catalog fails to load, export your work before leaving the world. Restore missing pack folders and index entries, then press **Ctrl+R**. A rejected menu save restores the previous files and leaves your changes in the editor.

## Edit and publish [OFFLINE-VERIFIED]

Open the relevant chapter, then the pencil. The active pack includes entries hidden by progression and `requiresMods`. Use lowercase ASCII letters, digits and underscores for IDs, 1–64 characters. Keep IDs stable across revisions: they identify saved progress and claims. Do not reuse a retired ID for unrelated content.

| Action | Control |
| --- | --- |
| Create a quest, label, zone or inventory grid | Right-click blank space. Import reads distinct item types from the player and carried bags once. The editor seeds text in the pack's default dictionary, English or the first available language. Other languages fall back to that text until translated. |
| Move and select | Drag a node. Alt-drag empty space for a rectangle. Choose 0.5 or 0.25 units; hold Shift for free placement. |
| Inspect or copy | Alt-click for properties. Right Alt-click for ID. Ctrl+C copies the quest. Ctrl+V keeps prerequisites, Ctrl+Shift+V drops them, Ctrl+Alt+V places a reference in another chapter. |
| Change dependencies | Right-click a prerequisite, choose Add or Remove, then click its dependent. A cycle rejects the operation. |
| Organize | Use + to add a group or chapter. Right-click a row to edit, reorder or delete it. Each chapter needs a quest. Remove the chapters before deleting a group. |
| Test | Alt+C and Alt+R send self-only completion and reset requests for a selected live quest. Use a disposable save outside a team. |
| Undo and redo | Ctrl+Z and Ctrl+Y keep 100 changes. A multi-selection drag or inventory import is one change. |

SP Ctrl+S writes the validated user pack or local development mod. Each JSON file uses UTF-8 without a BOM, sorted object keys, two-space indentation and LF. Arrays preserve order. The writer stages temporary files, reads them back, copies prior files to `.bak` and uses atomic replacement per file. A failed move triggers rollback. A process crash can interrupt a multi-file save. Back up your pack before editing. For read-only content use **More → Export local copy** under `KnoxQuest/exports/<packId>` in the game cache. Keep `.bak` files out of releases.

The cache keeps `.kq-<packId>-languages.json` beside the exported folder. It records which languages the last export wrote. After undo or reopening the editor, exporting again backs up and removes obsolete dictionaries from that list. Other language files stay in place. Distribute only the pack folder, without backups.

MP Ctrl+S stores a server draft. Use **More → Load draft** to resume. Validate, save and wait for confirmation before publishing. Another publication changes the base revision. Export unsaved changes before reopening a stale draft. Activity log includes inspection and role controls. Only SP and server admins manage Questmasters. Treat this as a trusted author role: it can define rewards. A world publication lives in server ModData. Export a copy to distribute the definitions as files.

The MP draft limit is 1,048,576 UTF-16 code units including translations. MP uses compact JSON with sorted keys. Each numbered chunk holds up to 6,000 units. The server keeps the last 32 activity entries. Back up the entire world. If the editor store is missing or its revision differs from `KnoxQuest_State.packRevision`, restore both tables from the same backup before resuming play.

## Vanilla evidence [OFFLINE-VERIFIED]

Run `python scripts/verify_vanilla.py PZ_INSTALL_DIR` with the path to the local game installation. It checks direct rewards, vanilla item names in both locales, and resource references with relative source paths and line numbers. Run `python scripts/test_validate.py` to check the language dictionaries and fixture separation without the game.

Checked against the local 42.23.0 installation: 132 item and icon IDs under `media/scripts/generated/items/`, 13 crafting recipes under `recipes/`, 15 entities under `entities/`, `Water` and `Petrol` in `fluids.txt` and `base:outdoorsman` in `characters/character_traits.txt`. The 17 perk identifiers occur in `media/lua/shared/RadioCom/ISRadioInteractions.lua:109–145`. The animal definitions are in `Definitions/animal/CowDefinitions.lua:177` and `SheepDefinitions.lua:206`. The guide has 541 keys in each language.

Visit and reward centers match the town labels in `media/maps/Muldraugh, KY/worldmap-annotations.lua`. These are map coordinates. They make no promise about spawned loot, enemies or safe paths.

| Town | X | Y | Source line |
| --- | ---: | ---: | ---: |
| Echo Creek | 3589 | 10952 | 181 |
| Muldraugh | 10754 | 9926 | 137 |
| Rosewood | 8159 | 11661 | 225 |
| Riverside | 6450 | 5430 | 126 |
| West Point | 11654 | 6864 | 115 |
| Brandenburg | 2056 | 6070 | 148 |
| Irvington | 2427 | 14185 | 170 |
| Louisville | 13077 | 2238 | 192 |

## Discovery and filters [OFFLINE-VERIFIED]

`pack.json` declares `id` (directory name), `nameKey`, `author`, `version` (string), `priority` (integer) and optional `requiresMods`. Higher priority comes first; ties sort by ID. Groups and chapters sort by ascending `order`, then ID. Prefix your IDs: each kind (group, chapter, quest, table) must be unique across packs. References stay inside their pack. A failed reload keeps the previous book and reports the error.

Example manifest for a separate, normally disabled demo directory `optional_demo/`:

```json
{"id":"optional_demo","nameKey":"IGUI_Demo_Title","author":"Example","version":"1","priority":10,"requiresMods":["ExampleDependency"],"replacesPacks":["vanilla_b42"]}
```

`ExampleDependency` is a placeholder. Replace it with the exact active mod ID. Every listed ID must be active. A missing requirement skips the pack before reading its content. Groups, chapters and quests can add their own requirements. Unreachable dependents disappear; an alternative branch stays visible if it can meet the original threshold. Links never contribute to totals or store progress. Validate even disabled packs before shipping.

### Replaced packs [OFFLINE-VERIFIED]

`replacesPacks` is optional. List unique pack IDs. A pack cannot name itself. Only a pack with enabled quests can hide another pack. The client ignores missing targets. If the combined rules would hide every playable pack, the book shows them all. Priority still controls sort order.

**Settings → Hide built-in field guide** takes precedence even when `vanilla_b42` is the only pack. To restore the guide, clear that checkbox. If another pack replaces the guide, also enable **Show replaced packs**. Both preferences are local to the client. Hidden packs stay in the server registry. Their IDs must remain unique, their progress and claims persist, and trackers and automatic grants still run. Bulk collection excludes hidden packs. Show the pack before editing it.

### Linux release check [OFFLINE-VERIFIED]

For deployment, list the exact folder IDs in `index.json` at each packs root. Include `pack.json` and `chapter_groups.json` in each pack. Companion indexes are optional. Include at least one `lang/<CODE>.json` file for validation. Name chapter and reward table files `<id>.json`. Keep `chapters/` and `reward_tables/` lowercase. `python scripts/validate_all.py` compares directory entries as strings, including staged mods under `build/*_staging/*/42/`. Pass `--pack-dir PATH` as well for a companion's schema, references and dependency graph. Run `python scripts/verify_vanilla.py PZ_INSTALL_DIR` to check the vanilla UI dependency.

## Authoring [OFFLINE-VERIFIED]

See [manifest](../schemas/pack.schema.json), [groups](../schemas/chapter_group.schema.json), [chapters](../schemas/chapter.schema.json), [tables](../schemas/reward_table.schema.json) and [theme](../schemas/theme.schema.json) for the complete fields and enums. Phase 1 authors must move loose packs into `packs/`, add a manifest, use camelCase fields and uppercase types, replace `rounded_square` with `rsquare`, and move inline choices to a table. Use `dependencyMode: "one"` for the former `one_completed` rule.

- `chapter_groups.json` contains `groups`. A chapter references one `groupId`. Each quest inherits its enclosing `chapterId`, `defaultSize` and `defaultShape`. Supply both `x` and `y` or omit both for automatic placement. One world unit is 108 logical pixels at 100%. `zones` use the top-left origin and positive `w`, `h` in the same units. `quest_links` entries use `questId`, `x`, `y` and must reference another chapter.
- `dependencies` names prerequisites anywhere in the pack. `all` is the default, `one` accepts any completed prerequisite. A positive `minRequiredDependencies` overrides the mode. Both completed and claimed quests unlock children. Optional quests do not count toward chapter completion. A hidden dependency line changes presentation only.
- Tasks have local IDs. Use `labelKey` for a specific instruction, `icon` or `item` for the slot, and a positive integer `count`, `level` or `amount` for the target. `CHECKMARK` confirms a step once. Optional tasks never block required steps.
- Rewards have local IDs and default to `teamReward: false`. `ITEM` needs `item`, `XP` needs `perk` and `amount`. `CHOICE`, `RANDOM`, `ALL_TABLE` and `LOOT_CRATE` reference a `tableId` with nonempty weighted leaf entries. Claim All and `autoClaim` skip choices. Choose one entry per CHOICE before a single claim.
- In a loaded world without a server handshake, the book allows browsing and pinning only. Ctrl+Shift+D exposes completion and reset in SP and to the authenticated MP admin role. Reset requires solo play outside a team. It clears task progress and completion flags. Earned stages, titles, issued crates, emergency timers and reserved rewards persist. Use a disposable save for testing. Run `python scripts/validate_all.py` for the repository or add `--pack-dir PATH` for a standalone pack.

### Custom titles and hints [OFFLINE-VERIFIED]

Every task, reward, optional bonus and reward table entry accepts two optional translation keys. `labelKey` overrides the display title. `hintKey` adds a player note to the tooltip and the item's **Where to find** tab. Both fields reference dictionary entries, never files. Put line breaks, `**bold**` and `{#F6C868}emphasis{}` in the translated value. The preset controls the accent color.

```json
{"id":"opener","type":"ITEM","item":"Base.TinOpener","hintKey":"q_can_opener_hint"}
```

For example, `lang/EN.json` can contain `{"q_can_opener_hint":"Check the **kitchen drawers**.\nTry the next house too."}`. Use the same key in `lang/RU.json`. The guide also includes hints for tweezers and a jack. Missing, empty or generic task titles use the game name where available. `item` is the primary full type. List alternatives in `items`; repeating the primary ID does not increase the displayed count. If the script name is unavailable, the book splits the short item name into words. Hold Shift to see the full ID.

Choose the pencil, Alt-click a quest and open **Tasks** or **Rewards**. Choose the editing language. Each property has one input. When editing another language, check the English reference below the field. Clear every translation to remove an optional override. Apply records one undo step. Ctrl+S uses the same pack dictionaries and sorted JSON as the rest of the editor. In MP, save a draft and publish after confirmation. A changed hint has no effect on task targets, claim IDs or payouts.

The editor accepts `orGroup` and `location` as legacy text metadata on tasks. They do not change completion rules. To require one of several tasks, set `optional: true` on every task. With a mix of required and optional tasks, all required tasks must be complete. Use `items` for alternative item types and coordinates for travel objectives.

## Phase 2.6 extensions [OFFLINE-VERIFIED]

- The offline fixture `Red kit` demonstrates `**bold**`, `{#F6C868}colored text{}`, a newline and `[[quest:ex_welcome|Last broadcast]]` in the localized `descKey` value. [OFFLINE-VERIFIED] Phase 4.5 draws colored spans in the preset accent for contrast. Do not encode different meanings with different hex values. Use a quest ID from the same pack. Hidden targets cannot be opened.
- An `optional: true` task can include `bonusRewards` with the same format as `rewards`. Keep reward IDs unique throughout the quest. Required steps alone suffice. A later bonus can become claimable without reopening earlier payouts.
- `schedule` defaults to `none`; `daily`, `weekly` or positive `cooldownSeconds` imply `repeatable`. `v_water_trade` repeats daily and `v_weekly_drive` repeats weekly. No penalties apply.
- `hideUntilUnlocked` on a chapter waits for any local quest to unlock. In a zone, `unlockQuestId` names a quest in the same pack. By default the zone and local nodes whose centers lie inside it stay hidden until that quest completes. Set `hideUntilUnlocked: false` to keep the zone visible. Put the unlocking quest outside the hidden region. Mixed automatic coordinates and explicit zones produce a reload warning; review placement before publishing.
- Optional [emergency_items.json](../schemas/emergency_items.schema.json) contains `items` with pack-local `id`, `labelKey`, `item`, optional positive `count` and positive `cooldownSeconds`. The emergency action on the right shows replacement items and delays. The server checks the pack and item IDs and reserves a per-username cooldown before delivery.

## Canvas and progression [OFFLINE-VERIFIED]

- Add `titleColor: "#RRGGBB"` to a group or chapter. The editor preserves this metadata. The book uses neutral chapter text and one selection accent. The chapter's `autofocusQuestId` must name a local quest. The first visit centers on it when visible; later visits restore the camera.
- Define `nodePresets` in `pack.json` or a chapter. For example, `{"hub":{"shape":"hexagon","size":2,"iconScale":0.68}}`. A chapter replaces a same-named pack preset. Reference it with `"nodePreset":"hub"`. Quest values override preset fields. `size` accepts 0.75–2.5. An explicit size replaces the tier multiplier. `iconScale` is a fraction of the diameter (0.3–1, default 0.68). See [Day One](../mod/42/media/data/packs/vanilla_b42/chapters/v_day_one.json).
- A chapter `canvasLabels` entry looks like `{"id":"base","textKey":"Base_Title","x":0,"y":-2,"color":"#94D2A0","scale":1.2,"lockPosition":true}`. Coordinates specify the center. Scale accepts 0.5–3. `lockPosition` reserves a placement constraint for the editor. Without `clickQuestId` a label passes input to the graph. A target must belong to the same pack and be visible.
- `hideDependencyLines` hides incoming edges and `hideDependentLines` hides outgoing edges until either endpoint is hovered. Both endpoints must be visible. Choose Chevrons in Settings to see direction on Day One. Theme palettes can override `dependencyRequiresColor` and `dependencyRequiredForColor`. Quests accept unique `tags` such as `["combat"]`. Ctrl+F accepts `#combat`. A matching `theme.json` `tagColors` entry marks the available label with the preset accent.
- `sequentialTasks: true` reveals steps through the first unfinished required task. A quest can override the chapter with `false`. The server rejects early submissions before consuming items. Optional steps can be completed later. A single event cannot advance two required steps of a sequence.
- Put `maxCompletableDependents: 1` on a parent to allow one completed direct child. The limit accepts integers from 1 to 2147483647. Alternative dependencies still occupy a slot. Incomplete siblings become `EXCLUDED` and leave the chapter total. Set `hideExcludedDependents: true` on the parent to hide them. Use `dependencyMode: "one"` where the branches meet so either path works. A team join cannot create or increase an excess. Existing completions from older packs remain valid. A repeating child releases its slot when its cycle expires. A parent reset alone does not. A shared `STAGE` belongs to the group, including members who later leave.

## Phase 3 companion mods [OFFLINE-VERIFIED]

Use `<modDir>/42/media/data/knoxquest_packs/<pack_id>/pack.json` and the same relative structure as above. Activate the content mod on both sides. No engine edits are needed. Java enumerates folders under each active version root. B42 Lua only lists filenames. To load every pack before the first player connects, include `knoxquest_packs/index.json` with `{"packs":["north_story","north_bonus"]}`. A single directory matching the lowercase mod ID works without an index. The engine includes `packs/index.json`.

For other folder names, the client reports `modId:pack_id;` hints with `request_sync`. The server accepts up to 4,096 characters, checks up to 32 unknown IDs per probe, restricts each to 64 lowercase ASCII letters, digits or underscores and reads only its own active mods. The hints cannot provide quests, paths or reward data. Use an index for large collections. The index is a startup list, not an access control list. Remove disabled packs or use `requiresMods`.

### Languages [OFFLINE-VERIFIED]

Use a flat UTF-8 string dictionary such as `lang/FR.json` with `{"Story_Title":"La crête"}`. Codes match `^[A-Z]{2,6}$`. Reserve `AUTO` for client preferences. The same rule applies to `defaultLanguage` in `pack.json` and the top-level dictionaries in a published draft. Existing EN/RU documents keep their format. Keep each translated value nonblank. Omit keys that have no translation yet. Validate with `python scripts/validate_all.py --pack-dir PATH`. A community pack needs at least one dictionary. Partial translations produce warnings. The shipped guide and engine UI require matching EN and RU keys.

`AUTO` follows the game. For a pack key the client tries the active code, `defaultLanguage` if supplied, `EN`, then the first translation in alphabetical code order. For example, with `"defaultLanguage":"DE"` a French player sees German before English when French is missing. Keys belong to their pack. Untranslated engine keys use the UI dictionaries. If no text exists, required labels show the key and item rows can use the game display name. Keep quest links inside the pack.

In Properties choose **+ Add language**, enter a new code and press Enter. Completion measures the share of distinct dictionary keys translated in that language. Switch languages as needed and click Apply once. Undo and redo cover all changes in that step. Save writes one file per code. The MP size limit covers all languages together. Older servers expect exactly EN and RU. Update the server before publishing a third language.

[OFFLINE-VERIFIED] Properties flags Cyrillic text in English fields for review. A proper name can be intentional. The book displays the author's text as written. For a Russian-first pack, set `"defaultLanguage":"RU"` and leave untranslated keys out of `lang/EN.json`. Copying Russian values into EN counts them as English translations and prevents fallback for those keys.

## Live task and reward fields [OFFLINE-VERIFIED]

| Type | Parameters and completion rule |
| --- | --- |
| `CHECKMARK`, `ITEM`, `FLUID` | Check once, match `item` by full type, or match a pure `fluid` type such as `Water` in litres. Optional `item` restricts fluid containers. Opening the book or quest checks counts. `consume:true` requires explicit Submit. Hand-ins skip equipped items and nonempty bags. Split fluid amounts use a tolerance of 0.00001 L. |
| `SKILL`, `KILL`, `SURVIVE`, `STAGE` | `perk` and `level`; player-attributed zombie deaths; `count` elapsed hours (`unit:"days"` for days); `stage` flag. |
| `CRAFT`, `BUILD`, `REPAIR` | Optional `target`: recipe name, entity script name or `BARRICADE`, `GENERATOR`. Examples: `SawLogs`, `Wood_Crate_Lvl1`. Repair requires a condition increase. |
| `ANIMAL` | `action`: `KILL`, `BUTCHER`, `PET`, `MILK`, `SHEAR`, `FEED`. Optional `animalType`. |
| `EAT`, `READ`, `HEAL`, `FISH`, `LOOT` | Optional full `item`. A generic meal excludes smoking. Healing accepts `action` `BANDAGE`, `DISINFECT` or `STITCH`. Fishing counts fish picked up with a rod. Loot checks a nearby source and subsequent ownership, once per item ID. Moving items between carried bags or retrieving a recorded personal deposit gives no credit, even when the deposit predates the task. Very large transfers can exceed the [server limits](API_CONTRACT_ZB_B4223.md#14-version-101-offline-verified). |
| `FARM`, `HARVEST` | Optional crop `target`. Farming accepts `action` `SEED` or `WATER`. |
| `DRIVE`, `VISIT` | Driver distance in world squares (`count`); visit a radius around `x`,`y` with optional `z`. A coordinate pair enables the map button for either type. |

`ITEM` grants `count` instances. `RANDOM` rolls `rolls` times with replacement and grants the results on claim. `CHOICE` grants the selected entry and uses a one-based wire index. `ALL_TABLE` grants each entry once. Vanilla inventory overflow drops at the player. Item deliveries are summarized for the recipient by localized item name and count; the player's notification setting chooses toast, chat or off. `XP` uses base `amount` with multipliers disabled and game caps intact.

Use `LOOT_CRATE` to issue a physical item that rolls when opened. It defaults to `KnoxQuest.LootCrate` (localized through `Translate/{EN,RU}/ItemName.json`); optional `item` selects a different physical type. Avoid generators: placement changes their identity, so preflight rejects them as crates. Empty and unequip a custom bag first. A refused opening preserves its contents and redemption record. **Open Reward Crate** appears at the top of the right-click menu for the inventory, a carried bag, or a reachable floor item or world container. The server checks the sender's saved crate ID, item type, table, pack and mod. World sources must be on the same level, no more than one tile away, reachable and permitted by safehouse and container locks. The server reserves the opening before removing the crate and granting its contents.

For a filled container use `{"id":"drink","type":"ITEM","item":"Base.WaterBottle","fluid":"Water","fluidAmount":0.5}`. The server replaces the new item's randomized contents before delivery. `fluidAmount` is litres per item and defaults to full capacity. An unknown fluid, incompatible container or overfill fails preflight.

Use `recipe` for `RECIPE`, a resource ID in `trait` for `TRAIT`, `title` for `TITLE`, `stage` for `STAGE`, and center `x`,`y` plus positive `w`,`h` for `MAP_REVEAL`. Select unlocked titles in Teams. Overhead titles stay off. Invalid grants fail preflight. If a PZ call throws during a grant, reserved claims stay blocked for manual review.

## Phase 4 distribution and timers [OFFLINE-VERIFIED]

- Joining combines each task's highest count, completed quests and stages. A player keeps personal claims when leaving, changing teams or rejoining. Unfinished repeatable tasks stay with the team, or with the owner on disband. For an all-optional task list, one task must reach its target. Partial counts alone cannot complete it.
- Each reward pays once per username by default. Set `teamReward: true` on the quest reward to give it to the first claimant for the team. This also applies to choices and crates. Keep quest and reward IDs stable. Leaving does not create another copy of an unclaimed team reward. When the owner disbands the team, the owner retains redemption rights.
- `daily` and `weekly` mean rolling 24-hour and 7-day intervals. The server uses the longer of that interval and `cooldownSeconds`. With only `repeatable: true`, the minimum is one second. Completion starts the timer; claiming extends it. At expiry the current completion resets, including unclaimed rewards. The next cycle requires fresh progress. See [ADR-010](DECISIONS.md#adr-010-team-membership-claims-and-cooldowns-offline-verified).
- For repeatable `SKILL`, `STAGE`, `SURVIVE` and `VISIT` tasks, press Check each cycle. The server reads the current condition. Passive refresh alone cannot trigger another payout. A reset affects only the expired quest. For A → B → C, a completed B still satisfies C after A resets.
- For `ITEM` and `EAT`, `items` lists other full types that count toward the same target as `item`. `BUILD` accepts `targets` as case-insensitive script-name fragments. `DRIVE` with `action: "ARRIVE"` requires a moving driver inside the `x`, `y`, `radius` area. `KILL` accepts `target: "CRAWLER"`. For event counts such as `KILL` and `LOOT`, `window: "20-4"` means 20:00 inclusive to 04:00 exclusive in game time.
- `FARM` also supports `PLOW`, `FERTILIZE` and `CURE` with a change in plant state. `COMPOST` counts distinct items transferred from the player's inventory into a nearby compost bin. A second deposit of the same item gives no additional credit. A generic `FARM` task also accepts qualifying deposits. `ARRIVE` checks the vehicle `target` and game-hour `window` when supplied. A `CRAFT` task can match a secondary output by `item`. Multiple matching products count once per action.

[UNVERIFIED] Test SP first. Dedicated servers need the same mod data and Lua in their active `Mods` list. Only UI clients require ZombieBuddy. Validate network delivery, saves and reloads in a disposable MP world before rollout.
