<div align="center">

<a href="assets/icon.svg"><img src="assets/icon.svg" width="136" height="136" alt="KnoxQuest icon"></a>

<h1>KnoxQuest</h1>

Visual quest trees, co-op teams, item inspector, and in-game editor for Project Zomboid Build 42.23.0.

**English** · [Русский](README_RU.md)

[Release 1.0.3](https://github.com/xhthc/knoxquest/releases/tag/v1.0.3) · [Download ZIP](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-client-v1.0.3.zip) · [Features](#what-knoxquest-includes) · [Controls](#controls)<br>[Installation](#installation) · [FAQ](#faq) · [Docs](#architecture-known-issues-and-docs) · [Changelog](CHANGELOG.md) · [Report a bug](https://github.com/xhthc/knoxquest/issues/new?template=bug_report.yml)

</div>

> [!IMPORTANT]
> Use **Project Zomboid `42.23.0`**. **Each client requires `ZombieBuddy 2.3.4+`**. **Dedicated servers run pure Lua** and need no ZombieBuddy.
>
> Minecraft's **FTB Quests** inspired the quest maps. KnoxQuest is an open-source, clean-room implementation under [MIT](LICENSE). It uses no FTB code or assets and has no affiliation with or endorsement from FTB Team or Feed The Beast.

> [!NOTE]
> You can hide the built-in guide in Settings and bring it back without losing progress. Quest packs live in JSON files outside the client JAR, so editing quests never triggers another ZombieBuddy approval.

## Compatibility and status

| Component | Status | Evidence |
|---|---|---|
| Original crafting error | **[LIVE-VERIFIED]** | The dedicated server logged [`LIVE-CRAFT-001`](docs/API_CONTRACT_ZB_B4223.md#15-version-102) when Lua tried to read `getCraftCount`. |
| B42 crafting fix | **[OFFLINE-VERIFIED]** | The tracker and game history both counted four successful crafts and skipped two failures. A dedicated server log confirming the fix for `LIVE-CRAFT-001` is still pending. |
| Lua server | **[OFFLINE-VERIFIED]** | Kahlua ran the scripts from the server ZIP with two simulated clients. Tests covered team updates, respawns and chapter claims. |
| ZombieBuddy 2.3.4 and ImGui | **[OFFLINE-VERIFIED]** | All four patch targets passed. The two ImGui contexts kept separate fonts and textures in both startup orders. |
| Single-player and dedicated Linux server | **[UNVERIFIED]** | Retest crafting, claims, saves and reconnects with the full mod list, solo and with two players. |
| Client startup with Viewpoint 0.1.7.2 | **[LIVE-VERIFIED]** | The project owner confirmed that ImGui loaded alongside Viewpoint and displayed Cyrillic on PC #1 (Intel Arc B580) and the GTX 1060 client. |

## Screenshots

Offline captures from `v1.0.1` at 1920 × 1080. The examples use `vanilla_b42`, `starter_pack`, simulated progress and a sample based on the game's `MakeJar` recipe.

| Quest graph | Quest details and rewards |
| :---: | :---: |
| ![Kitchen supplies and the two steps that unlock the tool shed](assets/screenshots/en/graph_overview.png) | ![Choose a tool after collecting three items](assets/screenshots/en/quest_modal.png) |

| Item Inspector: How to Craft | Item Inspector: Where to Find |
| :---: | :---: |
| ![Preserving four tomatoes with half a litre of water](assets/screenshots/en/item_inspector_craft.png) | ![Generator floor locations and relative container weights](assets/screenshots/en/item_inspector_loot.png) |

| Editing a pack from the main menu | Import / Export: ZIP and KXQ1 |
| :---: | :---: |
| ![Day One in the main menu editor](assets/screenshots/en/edit_mode.png) | ![Import and export ZIP archives and KXQ1 codes](assets/screenshots/en/import_export.png) |

## What KnoxQuest includes

Press **F9** to open the quest book. See what unlocks next, pin a task or look up where to find a generator. You can write your own quests from the main menu.

- **Vanilla B42 Survival Guide.** Follow 97 quests across 12 chapters in English or Russian. Three optional tasks consume supplies when you submit them. Check the description before handing anything in.
- **Quest maps.** Pan and zoom, follow links between chapters and pin tasks to the HUD. Choose from four themes or turn on **Reduce motion**.
- **Collect rewards.** Click the gift, choose **Current Chapter** or **All Chapters** and use the button below the list. Only visible chapters count. Pick choice rewards separately. Hover over a filled container to see the fluid and volume.
- **Item Inspector.** Hover over an item to preview ingredients and loot sources. Compare alternative quantities, fluids and container weights. Generator floor locations appear separately.
- **Teams.** Invite an online player or everyone in your safehouse. Teammates share progress and stages. Everyone gets a separate reward by default. With `teamReward: true`, only the first player to claim gets the reward.
- **Editor.** Click the pencil in the book to link quests across chapters and choose from [20 task types and 11 reward types](docs/PACK_FORMAT.md). In a loaded world you can also import items from your inventory. Undo up to 100 edits.
- **Import / Export.** Share a pack or companion mod as a ZIP. To share one chapter or quest, right-click it in Edit Mode and copy its `KXQ1:` code. It includes translations and referenced reward tables.
- **Languages.** `AUTO` follows the game language. In Properties, use **+ Add language** to translate a pack with the English source below each field.

## Controls

| Key or gesture | Action |
| --- | --- |
| `F9` | Toggle the book. Settings also offers `K`, `J`, `F8` and `Home`. |
| Click or `R` over an item | Open the inspector for **How to Craft** and **Where to Find**. Right-click a reward choice to inspect it without claiming it. |
| `U` over an item | Show uses in the **Used in** tab. |
| Hold `Shift` | Reveal item IDs and loot table keys. In Edit Mode, drag freely without snapping to the grid. |
| `Ctrl+F` | Search by name, ID, item or `#tag`. |
| `Ctrl+R` | Refresh the book after changing game data. |
| `Ctrl+Z` / `Ctrl+Y` | Undo / redo an edit. |
| `Ctrl+S` | Save a writable local pack or a multiplayer draft. Publish separately to update the server world. |
| `Alt` + drag | Draw a selection box on empty canvas in Edit Mode. |
| `Esc` | Close the topmost panel first, then the book. Release the key before opening the game menu. |

## Installation

> [!WARNING]
> Back up your world and **update the server and all clients together** to `v1.0.3` so everyone has the same quest requirements. Stop if a [checksum](#downloads-and-checksums) differs.

### Players

1. Install ZombieBuddy 2.3.4+ for Project Zomboid Build 42.23.0. Close the game.
2. Extract [KnoxQuest-client-v1.0.3.zip](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-client-v1.0.3.zip) into `Zomboid/mods/`. Check for `KnoxQuest/42/mod.info` directly under that directory. The client ZIP includes the fonts.
3. [Check the hash](#downloads-and-checksums) of `KnoxQuest/42/media/java/client/KnoxQuest_Client.jar`. Enable `KnoxQuest` and approve the matching JAR when prompted.
4. Press **F9** in the main menu to browse the guide. Load a world to complete quests and claim rewards.

### Dedicated Linux server

1. Stop the server. Extract [KnoxQuest-server-lua-only-v1.0.3.zip](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-server-lua-only-v1.0.3.zip) into its `Zomboid/mods/` directory. Enable `KnoxQuest`. The server needs no ZombieBuddy installation.
2. If you use custom packs, check `Zomboid/Lua/KnoxQuest/packs/index.json` against the folder names. Linux paths are case-sensitive. Copy unpublished packs and their index to clients too.
3. Restart the server. A `Questmaster` can edit existing packs and define rewards. Only admins can publish new packs. Test hand-ins and claims with two players on a copy of the world.

### Modpack authors

Start with [The Corner House](templates/starter_pack_mod/README.md), a bilingual pack with seven quests. Two kitchen quests give you eight nails to trade for a tool. To create a companion mod with unique IDs, run [`scripts/new_pack.py`](scripts/new_pack.py) from the repository root:

```bash
python scripts/new_pack.py --out build/RiverWatch --mod-id RiverWatch --pack-id river_watch --title "River Watch"
```

Enable the companion alongside KnoxQuest on both server and clients. For ZIP transfers, put incoming packs in `Zomboid/KnoxQuest/imports/` and collect exports from `Zomboid/KnoxQuest/exports/`. See the [pack guide](docs/PACK_FORMAT.md) for limits and publishing steps.

<details>
<summary>Build from source</summary>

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

The packaging script checks the [eight TTFs and five OFL licenses](mod/42/media/fonts/README.md) against `scripts/fonts.sha256`, builds and tests `KnoxQuest_Client.jar` and writes both ZIPs plus `SHA256SUMS.txt`. Without usable fonts the book falls back to English and ImGui's built-in font.

If you install directly from `mod/42/`, remove `media/java/client/` and the `ZBVersionMin`, `javaJarFile` and `javaPkgName` entries in `mod.info` from the server copy only.

</details>

### Downloads and checksums

`SHA256SUMS.txt` lists both ZIPs. Check the extracted JAR separately before clicking **Approve** in ZombieBuddy. Use `Get-FileHash -Algorithm SHA256 <path>` in PowerShell or `sha256sum <path>` on Linux.

| v1.0.3 file | SHA-256 |
|---|---|
| [Client ZIP](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-client-v1.0.3.zip) | `0b858da9c33561a8a310874f65e447dce1737ee19671ccbff318f86152a6eea1` |
| [Server ZIP](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-server-lua-only-v1.0.3.zip) | `3a782fa9d76e89fa8bc87cae41871b3bdf5457e330140697d10b22ace0a0f1b2` |
| `KnoxQuest_Client.jar` | `fa497f9f51d907b550ce4600c537b8f99e4af38f33ecba75ab48bea6d1489cc0` |
| [SHA256SUMS.txt](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/SHA256SUMS.txt) | `b1f835a00f95603203d21f7eb6438ee5c8f3f562bf324a40a7197a5df4b65c39` |

[All releases](https://github.com/xhthc/knoxquest/releases) · [v1.0.2 checksums](https://github.com/xhthc/knoxquest/releases/download/v1.0.2/SHA256SUMS.txt)

## FAQ

| Question | Answer |
| --- | --- |
| Does the server need ZombieBuddy? | No. Use the Lua-only ZIP on the dedicated server. Each player needs ZombieBuddy and the client ZIP. |
| Is it safe to add mid-wipe or to an existing save? | Live testing on existing worlds is pending. Back up the save and try a copy first. Check rewards, save, restart and reconnect before updating the live world. |
| Will editing quests trigger another approval prompt? | No. Quest JSON lives outside the JAR. A new client JAR can require approval again. |
| Does it work with Project Viewpoint? | Both clients loaded the book with Viewpoint. Its Settings window, input, camera control, Frame Generation and GPU performance still need in-game checks. |
| How do I hide or replace the 97-quest guide? | Select **Hide built-in field guide** in Settings. To restore the guide, clear that checkbox. If another pack replaces the guide, also enable **Show replaced packs**. Pack authors can set `"replacesPacks": ["vanilla_b42"]` in `pack.json` or use `new_pack.py --replace-vanilla`. |
| Does progress survive character death? | Yes, for the same username in the same world. The server keeps completions and reward claims across respawns. This passed a simulated multiplayer test. |

## Architecture, known issues and docs

- **Client.** ZombieBuddy loads `KnoxQuest_Client.jar` (Java 21 bytecode). Dear ImGui runs on the render thread with its own context and font atlas. The renderer restores the framebuffer and chains GLFW input callbacks. KnoxQuest signals to Viewpoint when the book is open so it can release the cursor.
- **Server.** Lua validates hand-ins, tracks teams, saves drafts and grants rewards. World `ModData` holds player records by username. Clients wait for the server's pack catalog before submitting actions.
- **Packs.** The client reads quest graphs, chapter groups, rewards, translations and `theme.json` from external JSON. Keep quest and reward IDs stable to preserve progress and claim history.

**Open for v1.1: `BUG-042` [UNVERIFIED].** External pack authors must correct their own translations. The editor flags Cyrillic in English fields. If Russian text appears in English mode, check `lang/EN.json` and the pack's [fallback language](docs/PACK_FORMAT.md#languages-offline-verified). Item and recipe names follow the game. Press **Ctrl+R** after changing game data.

### Documentation

- Pack authors: [Pack format and editor](docs/PACK_FORMAT.md) · [JSON schemas](schemas/) · [Starter pack](templates/starter_pack_mod/README.md)
- Engine: [Specification](docs/SPEC.md) · [Architecture](docs/ARCHITECTURE.md) · [Design decisions](docs/DECISIONS.md) · [Build 42.23.0 and ZombieBuddy API](docs/API_CONTRACT_ZB_B4223.md)
- Interface: [Design system](docs/DESIGN_SYSTEM.md) · [Motion and reduced motion](docs/MOTION_SPEC.md)
- Source: [Java client](java/) · [Build 42 mod](mod/42/) · [Validation and build scripts](scripts/) · [Artwork and screenshots](assets/)

[MIT license](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md) for Project Zomboid, ZombieBuddy, Dear ImGui / `imgui-java`, Project Viewpoint and SIL OFL-1.1 fonts.
