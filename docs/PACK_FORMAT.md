# External quest packs

## Installation [OFFLINE-VERIFIED]

Place one directory per pack in `mod/42/media/data/packs/`. The loader reads that directory on first open and on Ctrl+R. The shared `theme.json` sits beside `packs/`. Put UI strings in `media/lua/shared/Translate/{EN,RU}/IG_UI.json`. The JAR contains no content or preferences. Phase 2 reads this mod root only.

```text
packs/example_pack/
  pack.json
  chapter_groups.json
  chapters/getting_started.json
  reward_tables/tools.json
  reward_tables/starter_crate.json
  emergency_items.json
```

The vanilla example contains 3 groups, 5 chapters, 22 quests, 10 zones and 3 references. To preview a choice without trackers, confirm **Last broadcast**, go to **Field medicine**, then check both steps of **Red kit**. Pick a tile and claim it. The first reward remains available to Claim All. The workshop uses a two-of-three threshold. The county roads chapter links back to the tool roll.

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
- Tasks have local IDs. Use `labelKey` for a specific instruction, `icon` or `item` for the slot, and a positive integer `count`, `level` or `amount` for the target. Additional task and reward parameters are retained for trackers. `CHECKMARK` toggles one step. Optional tasks never block required steps.
- Rewards have local IDs and default to `teamReward: false`. `ITEM` needs `item`, `XP` needs `perk` and `amount`. `CHOICE`, `RANDOM`, `ALL_TABLE` and `LOOT_CRATE` reference a `tableId` with nonempty weighted leaf entries. Other reward kinds require `labelKey`. Claim All and `autoClaim` skip choices. Choose one entry per CHOICE before a single claim.
- Local preview only: no inventory changes, random rolls, payouts, repeat resets or server writes. Ctrl+Shift+D exposes preview completion. Reload preserves unchanged definitions. Run `python scripts/validate_all.py` to check the whole tree, or add `--pack-dir PATH` to check a standalone pack's structure. Only installed packs participate in shared translation checks.

## Phase 2.6 extensions [OFFLINE-VERIFIED]

- `Red kit` demonstrates `**bold**`, `{#F6C868}colored text{}`, a newline and `[[quest:ex_welcome|Last broadcast]]` in the localized `descKey` value. Use a quest ID from the same pack. Hidden targets cannot be opened.
- An `optional: true` task can include `bonusRewards` with the same format as `rewards`. Keep reward IDs unique throughout the quest. Complete the extra step before claiming to include its rewards. Required steps alone suffice. `autoClaim` can close the opportunity to finish a bonus.
- `schedule` defaults to `none`; `daily`, `weekly` or positive `cooldownSeconds` imply `repeatable`. The radio quest in `roads.json` displays a daily schedule and 86,400 seconds. No penalties apply.
- `hideUntilUnlocked` on a chapter waits for any local quest to unlock. In a zone, `unlockQuestId` names a quest in the same pack. By default the zone and local nodes whose centers lie inside it stay hidden until that quest completes. Set `hideUntilUnlocked: false` to keep the zone visible. Put the unlocking quest outside the hidden region. Mixed automatic coordinates and explicit zones produce a reload warning; review placement before publishing.
- Optional [emergency_items.json](../schemas/emergency_items.schema.json) contains `items` with pack-local `id`, `labelKey`, `item`, optional positive `count` and positive `cooldownSeconds`. Settings shows a preview. Server checks and replacement grants are future work [UNVERIFIED].

## Phase 3 companion mods [UNVERIFIED]

Each enabled content mod will own `<modDir>/42/media/data/knoxquest_packs/<pack_id>/pack.json` and the same relative structure as above. Optional `lang/EN.json` and `lang/RU.json` map keys to strings. Resolve pack text in the selected pack locale, then pack EN, then engine translations, then the key. Use namespaced IDs. The planned `ZomboidFileSystem.getModIDs()` scan will include active Workshop and local companion mods. The private 624-quest `CoopPack_QuestPack` will ship separately. Authors will not edit KnoxQuest files or its `IG_UI.json`. Phase 2.6 scans only the engine's `packs/` directory.
