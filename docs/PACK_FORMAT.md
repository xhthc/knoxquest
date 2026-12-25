# QuestBook External Pack Format

QuestBook separates the **public quest engine** from **quest content packs**. Any server or modpack can ship its own quests as pure JSON + `Translate/<LANG>/IG_UI.json` files without touching Java or altering `QuestBook_Client.jar`'s SHA-256.

## 1. Directory Structure of a Quest Pack

```text
<your_pack_mod>/42/media/
├── data/
│   └── <pack_id>/
│       ├── chapter_groups.json
│       ├── chapters/
│       │   └── <chapter_id>.json
│       └── reward_tables/
│           └── <table_id>.json
└── lua/shared/Translate/
    ├── EN/IG_UI.json
    └── RU/IG_UI.json
```

All JSON files conform to the JSON Schemas in [`schemas/`](../schemas/):
- `schemas/chapter_group.schema.json`
- `schemas/chapter.schema.json`
- `schemas/reward_table.schema.json`
- `schemas/theme.schema.json` (optional theme override)

## 2. Walkthrough: Built-in `example_pack`

`mod/42/media/data/example_pack/` demonstrates a minimal valid 1-chapter, 4-node DAG using strictly vanilla Project Zomboid items:

```text
[ex_welcome] (hexagon, checkmark -> Base.Bandage x2)
     ├──> [ex_water] (rounded_square, keep Base.WaterBottle -> PlantScavenging XP)
     └──> [ex_tools] (rounded_square, keep Base.Hammer -> choice: Base.Saw | Base.Screwdriver)
               └──> [ex_first_shelter] (diamond, depends on BOTH ex_water & ex_tools,
                                        build ANY x1 -> loot_crate: starter_crate)
```

Validate any pack before shipping using:
```bash
python scripts/validate_all.py
```

The validator verifies:
- JSON syntax & required fields against schema rules
- Unique quest/chapter/group/reward-table IDs
- Valid dependency references (no missing quest IDs)
- Acyclic DAG (topological cycle detection across chapters)
- Valid `loot_crate` -> `reward_table` references
- EN/RU translation key parity

## 3. Private Content-Pack Migration Notes (Future `CoopPack_QuestPack`)

> **Important:** Private/modpack-specific quests are **never** stored in the public `QuestBook` repository. They will live in a separate companion pack mod (`CoopPack_QuestPack`).

Audit notes recorded during Phase 0 for the future converter script (migrating legacy `build_ftb_quests.py` + `CoopPack_FTBQuests.lua` + `IGUI_CoopFTB_*`):

- **Legacy source layout:**
  - Generator script builds `CoopPack_FTBQuests.lua` (pure 7-bit ASCII) with `IGUI_CoopFTB_camp_*`, `IGUI_CoopFTB_ch_*`, `IGUI_CoopFTB_t_<id>`, `IGUI_CoopFTB_d_<id>`, and `IGUI_CoopFTB_rwt_*` keys written to `Translate/{RU,EN}/IG_UI.json`.
  - Quest rows map cleanly to QuestBook JSON:
    - `campaign` -> `chapter_groups.json` group
    - `chain` (`chapter:step`) -> `chapters/<id>.json` + auto-grid `(x, y)` layout
    - `req` (`a+b`) -> `dependencies: ["a", "b"]`, `dependency_requirement: "all_completed"`
    - `obj` (`COLLECT`, `SKILL`, `KILL`, `CRAFT`, `BUILD`, `EAT`, `READ`, `LOOT`, `ANIMAL`, `REPAIR`) -> QuestBook `tasks[]`
    - `rew` / `choice` (`ITEM`, `XP`, `TITLE`) -> QuestBook `rewards[]` (with `team_reward: false`)
- **Broken Legacy Item ID Replacements (Verified against `UnifiedCarts` Workshop `3841311674`):**
  - `coop42_015` reward `Base.FTZ_Wheelbarrow` -> replace with **`UnifiedCarts.Wheelbarrow`** (metal wheelbarrow, `DisplayName = Wheelbarrow`) or **`UnifiedCarts.WoodenWheelbarrow`** (craftable wooden wheelbarrow, `DisplayName = Wooden Wheelbarrow`).
  - `coop42_077` reward `Base.FTZ_GardenCart` -> replace with **`UnifiedCarts.GardenCart`** (`DisplayName = Garden Cart`).
