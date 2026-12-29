<div align="center">

<a href="assets/icon.svg"><img src="assets/icon.svg" width="136" height="136" alt="KnoxQuest icon"></a>

<h1>KnoxQuest</h1>

Visual quest trees, co-op teams, item inspector, and in-game editor for Project Zomboid Build 42.23.0.

**English** · [Русский](README_RU.md)

[Release 1.0.3](https://github.com/xhthc/knoxquest/releases/tag/v1.0.3) · [Download ZIP](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-client-v1.0.3.zip) · [Features](#what-knoxquest-includes) · [Controls](#controls)<br>[Installation](#installation) · [FAQ](#faq) · [Docs](#architecture-known-issues-and-docs) · [Changelog](CHANGELOG.md) · [Report a bug](https://github.com/xhthc/knoxquest/issues/new?template=bug_report.yml)

</div>

> [!IMPORTANT]
> Built for **Project Zomboid `42.23.0`**. **Each client requires `ZombieBuddy 2.3.4+`**. **Dedicated servers run pure Lua** and do not need ZombieBuddy.
>
> I was inspired by **FTB Quests** for Minecraft and built a similar quest book for Project Zomboid. KnoxQuest is written from scratch with no FTB code or assets, under the [MIT license](LICENSE). It is an independent project, not affiliated with or endorsed by FTB Team or Feed The Beast.

> [!NOTE]
> Playing with your own pack? In `v1.0.3` I added **Hide built-in field guide** to Settings. You can bring the guide back without losing progress. I’ve tested this build offline. A live dedicated-server log confirming the `LIVE-CRAFT-001` crafting fix and a full two-player co-op session are still pending.

## Compatibility and status

| Component | Status | Evidence |
|---|---|---|
| Client startup with Viewpoint 0.1.7.2 | **[LIVE-VERIFIED]** | On earlier builds I checked Dear ImGui and Cyrillic fonts in Project Zomboid 42.23.0 on Intel Arc B580 and NVIDIA GTX 1060. |
| `v1.0.3` automated tests | **[OFFLINE-VERIFIED]** | [Ubuntu and Windows](https://github.com/xhthc/knoxquest/actions/runs/52430893009) each passed 173 `CoreUnitTests` assertion groups, the editor tests and 2,240 motion assertions. |
| Original crafting error | **[LIVE-VERIFIED]** | A dedicated server logged [`LIVE-CRAFT-001`](docs/API_CONTRACT_ZB_B4223.md#15-version-102) when Lua tried to read `getCraftCount`. |
| B42 crafting fix (`v1.0.2+`) | **[OFFLINE-VERIFIED]** | The tracker and game history both counted four successful crafts. Two failed attempts left both counts at four. |
| Lua server and co-op sync | **[OFFLINE-VERIFIED]** | Kahlua ran the scripts from the server ZIP with two simulated clients, covering team updates, respawns, and chapter claims. |
| ZombieBuddy 2.3.4 and ImGui isolation | **[OFFLINE-VERIFIED]** | All four patch targets passed. Both ImGui contexts kept separate fonts and textures in either startup order. |
| Single-player and dedicated Linux server | **[UNVERIFIED]** | I still need to check crafting, claims, saves and reconnects with the full mod list, solo and with two players. |
| Viewpoint 0.1.7.2 live gameplay and Frame Generation | **[UNVERIFIED]** | Startup is verified on Arc B580 and GTX 1060, while extended input, cursor lock, and Frame Generation timings still need live checks. |

## Screenshots

Offline captures from `v1.0.1` at 1920 × 1080. They show the built-in `vanilla_b42` guide, `starter_pack`, simulated progress, and a sample based on the game's `MakeJar` recipe.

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

Press **F9** to open the quest book. In a world you can check what unlocks next, pin tasks to the HUD or look up where a generator spawns. You can build your own quest pack right from the main menu.

- **Vanilla B42 Survival Guide.** Follow 97 quests across 12 chapters in English or Russian. In `v1.0.3` I added hints for finding tires, unpacking garbage bags and handing in water. Three optional quests consume supplies when you submit them, so read the note before handing anything in.
- **Quest maps.** Pan and zoom across chapters, follow cross-chapter links and pin tasks to the HUD. Pick from four themes or turn on **Reduce motion**. Disabled **Check**, **Submit** and **Claim reward** buttons show a padlock.
- **Collect rewards.** Click the gift, pick **Current Chapter** or **All Chapters**, then click the button below the list. Only visible chapters count. Pick choice rewards separately. Hover over a filled container to check its fluid type and volume.
- **Item Inspector.** Hover over an item slot to preview recipes and loot spots. Compare alternative ingredients, fluid amounts and relative container weights. The standard list skips “Other location” when named sources exist and lists generator floor spawns separately. In the main menu, the inspector tells you to load a world for loot locations.
- **Co-op teams.** Invite an online player from the list or invite everyone in your safehouse. Teammates share task progress and stages. Each player gets their own reward by default; set `teamReward: true` when a reward should go only to the first player who claims it.
- **In-game editor.** Click the pencil icon in the book to link quests across chapters and choose from [20 task types and 11 reward types](docs/PACK_FORMAT.md). Inside a loaded world you can import items straight from your inventory, with up to 100 levels of undo.
- **Import and export.** Share a full pack or companion mod as a ZIP. To share a single chapter or quest, right-click it in Edit Mode and copy its `KXQ1:` code, which includes its translations and referenced reward tables.
- **Languages.** `AUTO` follows the game language. In Properties, click **+ Add language** to translate a pack with the English source shown under each field.

## Controls

| Key or gesture | Action |
| --- | --- |
| `F9` | Toggle the book. Settings also offers `K`, `J`, `F8`, and `Home`. |
| Click or `R` over an item | Open **How to craft** if there’s a recipe, or **Where to find** otherwise. Right-click a reward choice to inspect it without claiming it. |
| `U` over an item | Show uses in the **Used in** tab. |
| Hold `Shift` | Reveal item IDs and loot table keys. In Edit Mode, drag freely without snapping to the grid. |
| `Ctrl+F` | Search by name, ID, item, or `#tag`. |
| `Ctrl+R` | Refresh the book after changing game data. |
| `Ctrl+Z` / `Ctrl+Y` | Undo or redo an edit. |
| `Ctrl+S` | Save a writable local pack or a multiplayer draft. Publish separately to update the server world. |
| `Alt` + drag | Draw a selection box on empty canvas in Edit Mode. |
| `Esc` | Close the topmost panel first, then the book. Release the key before opening the game menu. |

## Installation

> [!WARNING]
> Back up your world and **update the server and all clients together** to `v1.0.3` so everyone has the same quest requirements. Stop if any [checksum](#downloads-and-checksums) differs.

### Players

1. Install ZombieBuddy 2.3.4+ for Project Zomboid Build 42.23.0 and close the game.
2. Extract [KnoxQuest-client-v1.0.3.zip](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-client-v1.0.3.zip) into `Zomboid/mods/`. Check that `KnoxQuest/42/mod.info` sits directly under that folder. The client ZIP already includes the fonts.
3. [Check the SHA-256 hash](#downloads-and-checksums) of `KnoxQuest/42/media/java/client/KnoxQuest_Client.jar`. Enable `KnoxQuest` in game and approve the matching JAR when ZombieBuddy asks.
4. Press **F9** in the main menu to browse or edit packs. Load a world to track quests, view loot spawns, and claim rewards.

### Dedicated Linux server

1. Stop the server. Extract [KnoxQuest-server-lua-only-v1.0.3.zip](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-server-lua-only-v1.0.3.zip) into its `Zomboid/mods/` directory and enable `KnoxQuest`. The server needs no ZombieBuddy installation.
2. If you run custom packs, check `Zomboid/Lua/KnoxQuest/packs/index.json` against the folder names because Linux paths are case-sensitive. Copy unpublished packs and their index to clients too.
3. Restart the server. A `Questmaster` can edit existing packs and define rewards, while only admins can publish new packs. Test hand-ins and claims with two players on a copy of the world first.

### Modpack authors

Start with [The Corner House](templates/starter_pack_mod/README.md), a bilingual template with seven quests. Two kitchen quests give you eight nails to trade for a tool. To generate a companion mod with unique IDs, run [`scripts/new_pack.py`](scripts/new_pack.py) from the repository root:

```bash
python scripts/new_pack.py --out build/RiverWatch --mod-id RiverWatch --pack-id river_watch --title "River Watch"
```

Enable the companion mod alongside KnoxQuest on both the server and clients. For ZIP transfers, place incoming archives in `Zomboid/KnoxQuest/imports/` and collect exports from `Zomboid/KnoxQuest/exports/`. See the [pack guide](docs/PACK_FORMAT.md) for limits and publishing steps.

<details>
<summary>Build from source</summary>

Validate schemas, pack DAGs, Linux filename casing, Lua 7-bit ASCII/Kahlua rules, and leak guards without any game files:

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

The packaging script checks the [eight TTFs and five OFL licenses](mod/42/media/fonts/README.md) against `scripts/fonts.sha256`, builds and tests `KnoxQuest_Client.jar`, and writes both ZIPs plus `SHA256SUMS.txt`. Without usable fonts, the book falls back to English and ImGui's built-in font.

For a manual Lua-only server build from `mod/42/`, remove `media/java/client/` and the `ZBVersionMin`, `javaJarFile` and `javaPkgName` lines in `mod.info` from the server copy only. Keep Workshop packages intact. ZombieBuddy 2.3.4 skips `media/java/client/` on dedicated servers.

</details>

### Downloads and checksums

[SHA256SUMS.txt](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/SHA256SUMS.txt) lists the hashes for both ZIPs. Check the extracted client JAR separately before clicking **Approve** in ZombieBuddy (`Get-FileHash -Algorithm SHA256 <path>` in PowerShell or `sha256sum <path>` on Linux).

| v1.0.3 file | Size | SHA-256 |
|---|---|---|
| [Client ZIP](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-client-v1.0.3.zip) | `1,990,680 B` | `0b858da9c33561a8a310874f65e447dce1737ee19671ccbff318f86152a6eea1` |
| [Server ZIP](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/KnoxQuest-server-lua-only-v1.0.3.zip) | `117,962 B` | `3a782fa9d76e89fa8bc87cae41871b3bdf5457e330140697d10b22ace0a0f1b2` |
| `KnoxQuest_Client.jar` (`fa497f9f51`) | `368,922 B` | `fa497f9f51d907b550ce4600c537b8f99e4af38f33ecba75ab48bea6d1489cc0` |
| [SHA256SUMS.txt](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/SHA256SUMS.txt) | `197 B` | `b1f835a00f95603203d21f7eb6438ee5c8f3f562bf324a40a7197a5df4b65c39` |

[All releases](https://github.com/xhthc/knoxquest/releases) · [v1.0.2 checksums](https://github.com/xhthc/knoxquest/releases/download/v1.0.2/SHA256SUMS.txt)

## FAQ

| Question | Answer |
| --- | --- |
| Does the server need ZombieBuddy? | No. Put the Lua-only ZIP on the dedicated server. Only players need ZombieBuddy and the client ZIP. |
| Is it safe to add mid-wipe or to an existing save? | Live testing on active worlds is still pending. Back up your save and test on a copy first: claim a reward, save, restart, and reconnect before touching your live world. |
| Will editing quests trigger another approval prompt? | No. Quest JSON lives outside the JAR. Changing `KnoxQuest_Client.jar` can trigger another ZombieBuddy approval prompt. |
| Does it work with Project Viewpoint? | On earlier builds I verified startup with Viewpoint 0.1.7.2 on Intel Arc B580 and NVIDIA GTX 1060. Both ImGui startup orders passed offline isolation tests. Settings, keyboard, mouse and camera recapture still need in-game checks. |
| How do I hide or replace the 97-quest guide? | Enable **Hide built-in field guide** in Settings, even if it’s your only pack. Bulk claims skip the guide. To bring it back, clear the checkbox. If another pack replaces it, also enable **Show replaced packs**. Pack authors can add `"replacesPacks": ["vanilla_b42"]` to `pack.json` or pass `--replace-vanilla` to `new_pack.py`. |
| Does progress survive character death? | Yes, for the same username in the same world. The server keeps completions and reward claims across respawns (verified in simulated multiplayer tests). |

## Architecture, known issues and docs

- **Client.** ZombieBuddy loads `KnoxQuest_Client.jar` (Java 21 bytecode). Dear ImGui runs on the render thread with its own context and font atlas. The renderer restores the framebuffer and chains GLFW input callbacks, and signals Project Viewpoint when the book opens so it can release the cursor.
- **Server.** Pure Lua validates hand-ins, tracks teams, saves drafts, and grants rewards. World `ModData` stores player records by username, and clients wait for the server's pack catalog before submitting actions.
- **Packs.** The client loads quest graphs, chapter groups, rewards, translations, and `theme.json` from external JSON. Keep quest and reward IDs stable across updates so player progress and claim history stay intact.

**Open for v1.1: `BUG-042` [UNVERIFIED].** External pack authors maintain their own translations. The editor flags Cyrillic text inside English fields. If Russian text shows up in English mode, check `lang/EN.json` and the pack's [fallback language](docs/PACK_FORMAT.md#languages-offline-verified). Item and recipe names follow your game language; press **Ctrl+R** after changing game data.

### Documentation

- Pack authors: [Pack format and editor](docs/PACK_FORMAT.md) · [JSON schemas](schemas/) · [Starter pack](templates/starter_pack_mod/README.md)
- Engine: [Specification](docs/SPEC.md) · [Architecture](docs/ARCHITECTURE.md) · [Design decisions](docs/DECISIONS.md) · [Build 42.23.0 and ZombieBuddy API](docs/API_CONTRACT_ZB_B4223.md)
- Interface: [Design system](docs/DESIGN_SYSTEM.md) · [Motion and reduced motion](docs/MOTION_SPEC.md)
- Source: [Java client](java/) · [Build 42 mod](mod/42/) · [Validation and build scripts](scripts/) · [Artwork and screenshots](assets/)

[MIT license](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md) for Project Zomboid, ZombieBuddy, Dear ImGui / `imgui-java`, Project Viewpoint, and SIL OFL-1.1 fonts.
