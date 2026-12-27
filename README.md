<p align="center">
  <img src="assets/github_banner.svg" alt="KnoxQuest" width="100%">
</p>

<p align="center">
  English | <a href="README_RU.md">Русский</a>
</p>

KnoxQuest is a visual, graph-based quest book for **Project Zomboid Build 42** (single-player and dedicated multiplayer). Press **F9** to open chapter maps, track progression with friends, inspect item recipes and loot tables, and edit quest packs in game.

The project was inspired by **Minecraft's FTB Quests**. It is an independent, clean-room implementation with zero copied code or assets, and is not affiliated with or endorsed by FTB Team or Feed The Beast.

## Screenshots

All captures show built-in `vanilla_b42` and `starter_pack` content only (`1920 x 1080` PNG, no private packs or server data). Five captures use the Russian UI and one uses English; additional English captures will follow `v1.0.1`.

| Quest Graph & Reward Toast | Quest Modal & Rewards |
| :---: | :---: |
| ![Quest graph overview with completed node and reward toast](assets/screenshots/graph_overview.png) | ![Quest modal showing tasks, rewards, and prerequisite wing](assets/screenshots/quest_modal.png) |

| Item Inspector: How to Craft | Item Inspector: Where to Find |
| :---: | :---: |
| ![Item Inspector How to Craft tab](assets/screenshots/item_inspector_craft.png) | ![Item Inspector Where to Find tab](assets/screenshots/item_inspector_loot.png) |

| Visual Edit Mode (Main Menu) | Portable Import / Export |
| :---: | :---: |
| ![In-game Main Menu Edit Mode with zones and toolbar](assets/screenshots/edit_mode.png) | ![Import and Export modal for ZIP archives and KXQ1 codes](assets/screenshots/import_export.png) |

## Features

- **Full-canvas quest trees:** pan and zoom DAG maps with 10 vector node shapes (`circle`, `square`, `rsquare`, `diamond`, `pentagon`, `hexagon`, `octagon`, `heart`, `gear`, `none`), 4 theme presets (`Knox Native`, `FTB Tactile`, `Field Manual`, `Tactical Slate`), tinted zones, floating labels, cross-chapter links, real PZ item textures, and `MotionFX` transitions (with a **Reduce motion** toggle).
- **Built-in Vanilla B42 Survival Guide (`vanilla_b42`):** 97 quests across 12 chapters, 6 groups, and 6 reward tables in English and Russian. Three optional tasks consume supplies on submission; check descriptions before handing items in.
- **20 task types and 11 reward types:** `CHECKMARK`, `ITEM`, `FLUID`, `SKILL`, `KILL`, `CRAFT`, `BUILD`, `EAT`, `SURVIVE`, `ANIMAL`, `LOOT`, `VISIT`, `READ`, `FARM`, `FISH`, `HARVEST`, `REPAIR`, `DRIVE`, `HEAL`, `STAGE`, plus `ITEM`, `XP`, `CHOICE`, `RANDOM`, `ALL_TABLE`, `LOOT_CRATE`, `TITLE`, `RECIPE`, `TRAIT`, `MAP_REVEAL`, and `STAGE`.
- **Co-op Teams:** shared task progress and stages, personal payouts by default (`teamReward=false`), team colors, personal titles, online player picker, and **Invite Safehouse**. All validation, persistence, and reward grants run on the pure-Lua server keyed by `username`.
- **Built-in Item Inspector:** hover any item for a quick preview (hold **Shift** to reveal raw item IDs and loot table keys), click or press **R** for recipes (*How to Craft*), press **U** for uses, and check *Where to Find* loot distribution weights. Right-click a `CHOICE` slot to inspect it without claiming.
- **In-game Visual Edit Mode:** works in world and in the Main Menu for local packs. Includes **+ New Pack**, 100-step Undo/Redo (`Ctrl+Z` / `Ctrl+Y`), grid snap or **Shift** free placement, **Alt**-drag box selection, inventory-to-quest import, the `Questmaster` role, and multiplayer **Draft -> Publish** workflow.
- **Portable Import / Export:** export or import `.zip` portable packs and standalone companion mods via `Zomboid/KnoxQuest/imports/` and `Zomboid/KnoxQuest/exports/`. Right-click any chapter or quest in Edit Mode to copy a `KXQ1:` clipboard code (Base64 + gzip + CRC32) with its translations and referenced reward tables.
- **Language handling:** **Auto** follows the Project Zomboid game language. Properties lets you switch editing languages, add a new code via **+ Add language** (for example `PL`), and view the English source text underneath while translating.

Default keybind is **F9** (configurable to `F9`, `K`, `J`, `F8`, or `Home` in Settings).

## Architecture

KnoxQuest splits rendering from authoritative game logic:

- **Client (`KnoxQuest_Client.jar`):** Java 21 bytecode loaded through ZombieBuddy `2.3.4+`. Renders with Dear ImGui inside an isolated `ImGuiContext` and `ImFontAtlas` on the RenderThread (`ImGuiImplGl3("#version 130")`, FBO save/restore, no `ImGuiImplGlfw`, chained GLFW char/scroll callbacks). Coexists cleanly with **Project Viewpoint `0.1.7.2`** via a lightweight Lua popup anchor.
- **Dedicated Server (pure Lua):** ZombieBuddy skips `media/java/client/` on servers. All progress tracking, hand-in validation, team state, draft storage, and reward grants live in `mod/42/media/lua/{shared,server}/`.
- **External JSON packs:** quest graphs, chapter groups, reward tables, translations, settings, and `theme.json` live outside `KnoxQuest_Client.jar`. Editing quests leaves the JAR SHA-256 unchanged, so players do not get repeated `mod_approvals.json` prompts.

## Installation & Usage

### Players (Client)

1. Install **ZombieBuddy `2.3.4+`** for Project Zomboid Build `42.23.0`.
2. Extract the KnoxQuest client archive into `Zomboid/mods/` (or install the mod folder containing `42/mod.info`, `42/media/java/client/KnoxQuest_Client.jar`, and fonts).
3. Approve `KnoxQuest_Client.jar` in ZombieBuddy when prompted (its SHA-256 is verified against `mod_approvals.json`).
4. When building from source, place the eight SIL OFL-1.1 TTF fonts and five license files listed in [`mod/42/media/fonts/README.md`](mod/42/media/fonts/README.md) into `mod/42/media/fonts/` and restart the game. Without a usable font set, the book falls back to English with ImGui's built-in font.

### Dedicated Linux Server

No ZombieBuddy installation is required on the server. Extract the Lua-only server archive (`KnoxQuest-server-lua-only-v*.zip`) into the server's `Zomboid/mods/` directory. If installing directly from this repository's `mod/42/` folder, remove the Java client directory and strip `ZBVersionMin`, `javaJarFile`, and `javaPkgName` from the server copy of `mod.info`. Keep folder and JSON filename casing exact on Linux (`docs/PACK_FORMAT.md`).

User packs live under `Zomboid/Lua/KnoxQuest/packs/` with an `index.json` listing enabled folder IDs. On multiplayer servers, grant the `Questmaster` role only to authors you trust with reward definitions.

### Modpack Authors

Use the seven-quest bilingual companion template under [`templates/starter_pack_mod/`](templates/starter_pack_mod/README.md), or scaffold a new companion mod with unique IDs:

```bash
python scripts/new_pack.py --out build/RiverWatch --mod-id RiverWatch --pack-id river_watch --title "River Watch"
```

Add `"replacesPacks": ["vanilla_b42"]` (or pass `--replace-vanilla`) to hide the built-in guide by default. See [`docs/PACK_FORMAT.md`](docs/PACK_FORMAT.md) for schemas, limits, and pack priority rules.

## Development & Building from Source

Check schemas, pack DAGs, Linux filename casing, Lua 7-bit ASCII/Kahlua rules, and leak guards without any game files:

```bash
python scripts/validate_all.py
python scripts/test_validate.py
```

Build with local Project Zomboid `42.23.0` and ZombieBuddy `2.3.4`:

1. Copy `gradle.properties.example` to `gradle.properties` (gitignored) or set `PZ_INSTALL_DIR` and `ZOMBIEBUDDY_JAR`.
2. See [`java/README.md`](java/README.md) for Gradle tasks and offline ZombieBuddy weaving tests.
3. Build and test the client JAR with `powershell -ExecutionPolicy Bypass -File scripts/build_java.ps1`.
4. Package client and Lua-only server archives under `build/release/` with:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/package_release.ps1 -FontsDir <font-directory>
```

The packaging script verifies all eight TTFs and five OFL texts against `scripts/fonts.sha256`, builds and tests `KnoxQuest_Client.jar`, and outputs both ZIPs plus `SHA256SUMS.txt`.

## Status & Known Issues

This `main` branch holds the `v1.0.0` engine and survival guide. Core loaders, editor history, Kahlua server handlers, four ZombieBuddy patch targets, and isolated ImGui contexts pass offline checks (`[OFFLINE-VERIFIED]`), and `v1.0.0` is running in live SP/MP test sessions on Build `42.23.0` (Intel Arc B580). Full two-client dedicated server acceptance and GTX 1060 timings are still pending (`[UNVERIFIED]`).

**No public GitHub Release or `v1.0.0` tag is published yet.** A `v1.0.1` bugfix pass is underway before tagging the first public release. Known items queued for `v1.0.1`:

- Rejecting non-empty custom inventory containers configured as `LOOT_CRATE` rewards before removal so stored player items cannot be lost.
- Tracker edge cases for `BARRICADE` via `ISBuildIsoEntity`, incremental `WATER` actions, animated `PET` completion, hanging `BUTCHER` hooks, split-bottle float thresholds (`0.9 + 0.1` L), and `LOOT`/`COMPOST` batch limits.
- Build 42 `OutputMapper` result/ingredient pairing in the Item Inspector.
- Excluding wildcard `item 1 [*]` recipes gated by `OnTest` scripts from unrelated item *Uses* lists.
- Displaying attached recipe fluid requirements and per-alternative ingredient quantities.
- Localizing procedural container names, showing *Where to Find* even when a packing/unpacking recipe exists, and reporting generator floor spawn rooms.
- Minor UI and sync fixes (chat-only notification fallback in SP, held `Escape` release guard, delta sequencing, and admin reopening of unpublished MP drafts).

## Repository Layout

- `assets/` — brand SVGs (`logo.svg`, `wordmark.svg`, `github_banner.svg`) and curated screenshots.
- `java/` — Gradle project (`--release 21`) for `KnoxQuest_Client.jar` and offline tests.
- `mod/42/` — Build 42 mod payload (`mod.info`, `media/data/`, `media/fonts/`, `media/lua/{shared,server,client}/`).
- `schemas/` — JSON Schemas for themes, pack manifests, groups, chapters, reward tables, and emergency items.
- `templates/starter_pack_mod/` — seven-quest companion mod template.
- `scripts/` — validator, scaffold generator, vanilla verifier, brand renderer, build and release scripts.
- `docs/` — architecture ([ARCHITECTURE.md](docs/ARCHITECTURE.md)), specification ([SPEC.md](docs/SPEC.md)), pack format ([PACK_FORMAT.md](docs/PACK_FORMAT.md)), B42.23.0/ZB 2.3.4 API contract ([API_CONTRACT_ZB_B4223.md](docs/API_CONTRACT_ZB_B4223.md)), design system ([DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md)), motion spec ([MOTION_SPEC.md](docs/MOTION_SPEC.md)), and ADRs ([DECISIONS.md](docs/DECISIONS.md)).

## License & Credits

MIT License. See [`LICENSE`](LICENSE) and [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for external dependency notices (Project Zomboid, ZombieBuddy, Dear ImGui / `imgui-java`, Project Viewpoint coexistence, and SIL OFL-1.1 fonts).
