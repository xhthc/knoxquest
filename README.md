<p align="center">
  <img src="assets/github_banner.svg" alt="KnoxQuest" width="100%">
</p>

<p align="center">
  <a href="README.md">English</a> | <a href="README_RU.md">Русский</a><br>
  <a href="https://github.com/xhthc/knoxquest/releases/latest">Releases</a> · <a href="#features">Features</a> · <a href="#controls">Controls</a> · <a href="#installation">Installation</a> · <a href="#faq">FAQ</a> · <a href="templates/starter_pack_mod/README.md">Starter Pack</a> · <a href="#documentation">Docs</a>
</p>

KnoxQuest adds a quest book to Project Zomboid for solo play and co-op on dedicated servers. Press **F9** to see which quests unlock next, pin a task or find out where to look for a generator. The built-in survival guide has 97 quests. You can write your own from the main menu.

Minecraft's FTB Quests inspired the chapter maps. KnoxQuest is an independent clean-room implementation that uses no FTB code or assets. It is neither affiliated with nor endorsed by FTB Team or Feed The Beast.

## At a glance

| Component | Requirements and links |
| --- | --- |
| Game | Project Zomboid Build 42.23.0 |
| Client requirement | ZombieBuddy 2.3.4+ |
| Server requirement | Pure Lua. No ZombieBuddy required. |
| Latest release | [v1.0.1](https://github.com/xhthc/knoxquest/releases/tag/v1.0.1) · [Downloads and checksums](#downloads-and-checksums) · [MIT](LICENSE) |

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

## Features

- **Vanilla B42 Survival Guide.** Follow 97 quests across 12 chapters in English or Russian. Three optional tasks consume supplies when you submit them. Check the description before handing anything in.
- **Quest maps.** Pan and zoom, follow links between chapters and pin tasks to the HUD. Choose from four themes or turn on **Reduce motion**.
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
| `Ctrl+Z` / `Ctrl+Y` | Undo / redo an edit. |
| `Ctrl+S` | Save a writable local pack or a multiplayer draft. Publish separately to update the server world. |
| `Alt` + drag | Draw a selection box on empty canvas in Edit Mode. |
| `Esc` | Close the topmost panel first, then the book. Release the key before opening the game menu. |

## Downloads and checksums

[Latest release](https://github.com/xhthc/knoxquest/releases/latest) · [v1.0.1 checksums](https://github.com/xhthc/knoxquest/releases/download/v1.0.1/SHA256SUMS.txt)

Download the ZIP for your role. `SHA256SUMS.txt` covers both archives. Check the extracted JAR separately before clicking **Approve** in ZombieBuddy. If a hash differs, stop.

| v1.0.1 file | SHA-256 |
| --- | --- |
| [KnoxQuest-client-v1.0.1.zip](https://github.com/xhthc/knoxquest/releases/download/v1.0.1/KnoxQuest-client-v1.0.1.zip) | `68e49e4230c47a8d0fbeb082b4cf6be992933b3b536f319e893f86c88a0d6ef6` |
| [KnoxQuest-server-lua-only-v1.0.1.zip](https://github.com/xhthc/knoxquest/releases/download/v1.0.1/KnoxQuest-server-lua-only-v1.0.1.zip) | `40d7ba9fd1914c3f01d8aa1b21e3b3ff323b723a383a405bede920cd525527d1` |
| `KnoxQuest_Client.jar` | `55afc18886b7932f12b7f4115440765a219ade023bc2291aa591e3a8f545479d` |

Run `Get-FileHash -Algorithm SHA256 <path>` in PowerShell or `sha256sum <path>` on Linux. Replace `<path>` with the file you want to check.

## Installation

Back up existing saves. Update the server and clients together: `v1.0.1` changes transfer and progress messages. See the [changelog](CHANGELOG.md).

### Players

1. Install ZombieBuddy 2.3.4+ for Project Zomboid Build 42.23.0. Close the game.
2. Extract the client ZIP into `Zomboid/mods/`. Check for `KnoxQuest/42/mod.info` directly under that directory. The client ZIP includes the fonts.
3. [Check the hash](#downloads-and-checksums) of `KnoxQuest/42/media/java/client/KnoxQuest_Client.jar`. Enable `KnoxQuest` and approve the matching JAR when prompted.
4. Press **F9** in the main menu to browse the guide. Load a world to complete quests and claim rewards.

### Dedicated Linux server

1. Stop the server. Extract the Lua-only ZIP into its `Zomboid/mods/` directory. Enable `KnoxQuest`. The server needs no ZombieBuddy installation.
2. If you use custom packs, check `Zomboid/Lua/KnoxQuest/packs/index.json` against the folder names. Linux paths are case-sensitive. Copy unpublished packs and their index to clients too.
3. Restart the server. A `Questmaster` can edit existing packs and define rewards. Only admins can publish new packs. Test hand-ins and claims with two players on a copy of the world.

### Modpack authors

Start with [The Corner House](templates/starter_pack_mod/README.md), a bilingual pack with seven quests. Two kitchen quests give you eight nails to trade for a tool. To create a companion mod with unique IDs, run this from the repository root:

```bash
python scripts/new_pack.py --out build/RiverWatch --mod-id RiverWatch --pack-id river_watch --title "River Watch"
```

Enable the companion alongside KnoxQuest on both server and clients. For ZIP transfers, put incoming packs in `Zomboid/KnoxQuest/imports/` and collect exports from `Zomboid/KnoxQuest/exports/`. See the [pack guide](docs/PACK_FORMAT.md) for limits and publishing steps.

### Build from source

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

## FAQ

| Question | Answer |
| --- | --- |
| Does the server need ZombieBuddy? | No. Use the Lua-only ZIP on the dedicated server. Each player needs ZombieBuddy and the client ZIP. |
| Is it safe to add mid-wipe or to an existing save? | Live testing on existing worlds is pending. Back up the save and try a copy first. Check rewards, save, restart and reconnect before updating the live world. |
| Will editing quests trigger another approval prompt? | No. Quest JSON lives outside the JAR. A new client JAR can require approval again. |
| Does it work with Project Viewpoint? | Both ImGui startup orders passed offline tests. With Viewpoint 0.1.7.2, the Settings screen, keyboard, mouse and camera still need an in-game check. |
| How do I replace the 97-quest guide? | Add `"replacesPacks": ["vanilla_b42"]` to your pack's `pack.json` or run `new_pack.py` with `--replace-vanilla`. Enable the pack. **Show replaced packs** brings the guide back without deleting progress. |
| Does progress survive character death? | Yes, for the same username in the same world. The server keeps completions and reward claims across respawns. This passed a simulated multiplayer test. |

## Architecture

- **Client.** ZombieBuddy loads `KnoxQuest_Client.jar` (Java 21 bytecode). Dear ImGui runs on the render thread with its own context and font atlas. The renderer restores the framebuffer and chains GLFW input callbacks. KnoxQuest signals to Viewpoint when the book is open so it can release the cursor.
- **Server.** Lua validates hand-ins, tracks teams, saves drafts and grants rewards. World `ModData` holds player records by username. Clients wait for the server's pack catalog before submitting actions.
- **Packs.** The client reads quest graphs, chapter groups, rewards, translations and `theme.json` from external JSON. Keep quest and reward IDs stable to preserve progress and claim history.

## Known issues and v1.1 roadmap

[OFFLINE-VERIFIED] Tests cover B42 script objects, the Kahlua server with two simulated clients, four ZombieBuddy patch targets and both ImGui initialization orders. [UNVERIFIED] Live SP, a dedicated server with two players, save/reconnect, the full mod list and GTX 1060 performance still need testing.

Still open for v1.1:

- Craft tasks can miss secondary products. Use explicit `COMPOST` tasks. Driver arrival checks can ignore time and vehicle filters.
- Large clipboard codes can exceed the native buffer. Use ZIP for large transfers. Check the destination chapter, placement and task order after pasting. The main menu item picker can be empty.
- Importing a pack whose ID belongs to an installed mod can fail without offering **Rename**. Give the copy a unique ID before importing it.
- If the game recreates its GLFW window, text input, scrolling and clicks can stop working. The first menu frame can show the default theme before your settings load.
- Long prerequisite names can be cut short at high UI scale. Game item names may stay in the previous language until reconnect. Pins and camera positions can carry over between worlds with matching IDs. A reward preview can omit a bottle's contents.

## Documentation

- Pack authors: [Pack format and editor](docs/PACK_FORMAT.md) · [JSON schemas](schemas/) · [Starter pack](templates/starter_pack_mod/README.md)
- Engine: [Specification](docs/SPEC.md) · [Architecture](docs/ARCHITECTURE.md) · [Design decisions](docs/DECISIONS.md) · [Build 42.23.0 and ZombieBuddy API](docs/API_CONTRACT_ZB_B4223.md)
- Interface: [Design system](docs/DESIGN_SYSTEM.md) · [Motion and reduced motion](docs/MOTION_SPEC.md)
- Source: [Java client](java/) · [Build 42 mod](mod/42/) · [Validation and build scripts](scripts/) · [Artwork and screenshots](assets/)

## License & Credits

MIT License. See [`LICENSE`](LICENSE) and [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for external dependency notices (Project Zomboid, ZombieBuddy, Dear ImGui / `imgui-java`, Project Viewpoint coexistence, and SIL OFL-1.1 fonts).
