<div align="center">

<a href="assets/icon.svg"><img src="assets/icon.svg" width="136" height="136" alt="KnoxQuest icon"></a>

<h1>KnoxQuest</h1>

**KnoxQuest** adds a visual quest book to Project Zomboid Build 42 with branching quest trees, co-op teams, a built-in recipe and loot inspector, and an in-game editor.

**English** · [Русский](README_RU.md)

[Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3865606817) · [Release 1.0.4](https://github.com/xhthc/knoxquest/releases/tag/v1.0.4) · [Download ZIP](https://github.com/xhthc/knoxquest/releases/download/v1.0.4/KnoxQuest-client-v1.0.4.zip) · [Features](#what-knoxquest-includes) · [Controls](#controls)<br>[Installation](#installation) · [FAQ](#faq) · [Docs](#architecture-known-issues-and-docs) · [Changelog](CHANGELOG.md) · [Report a bug](https://github.com/xhthc/knoxquest/issues/new?template=bug_report.yml)

</div>

I built KnoxQuest for my own solo and co-op runs. What I liked about **FTB Quests** in Minecraft was being able to follow a branch and see what I’d need next. I wanted to do that in Zomboid without alt-tabbing to the wiki. Once I had a book I liked playing with, I fleshed out the editor and released the whole thing as open source so you could write your own quests too.

> [!IMPORTANT]
> For **Project Zomboid `42.23.0`**, each player needs [ZombieBuddy 2.3.4+](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853). Dedicated servers run KnoxQuest in pure Lua without ZombieBuddy.

> [!NOTE]
> I’ve tested `v1.0.4` offline. I still need to confirm crafting on a dedicated server and play through a full session with two players. Back up your world before trying it on an existing save.

## What KnoxQuest includes

### Your first supply run

Press **F9** to open the book. The built-in survival guide has 97 quests in 12 chapters, in English and Russian. Start by filling a bottle at the sink or finding a second way out of the house. Later you can follow the generator checklist or gather a spare tire, a jack and a lug wrench for the road.

Drag the map to pan, scroll to zoom and follow the branches to see what unlocks next. Pin a quest to keep it on your HUD when you close the book. If you’re looking for a generator, click its icon in the book. The **Item Inspector** lists floor spawns separately from containers. For craftable items you can compare ingredients, check fluid amounts and see which recipes use what you’ve found.

### Progress and rewards

**Check** leaves supplies in your inventory. Three optional quests ask you to **Submit** supplies instead. For example, you can trade two plain bandages for a sterile one. Click the gift to collect rewards from the current chapter or all visible chapters. If a reward offers a choice, pick it separately.

In co-op, invite a player or your whole safehouse from **Teams**. You share task progress and stages, but each player gets their own rewards by default. Pack authors can set `teamReward: true` to give a reward to the first teammate who claims it.

### Make your own quests

Open the book from the main menu and click the pencil to edit a local pack. Link quests across chapters and choose from [20 task types and 11 reward types](docs/PACK_FORMAT.md). The editor remembers up to 100 changes. In a loaded world you can also pull items straight from your inventory.

Use **+ Add language** in Properties to translate a pack alongside the English text. Share a pack or companion mod as a ZIP. For a single quest or chapter, right-click it in Edit Mode and copy its `KXQ1:` code, including translations and referenced reward tables. The [starter pack](#modpack-authors) shows how two quests can lead to the same reward choice.

## Compatibility and status

| Component | Status | Evidence |
|---|---|---|
| Client startup with Viewpoint 0.1.7.2 | **[LIVE-VERIFIED]** | On earlier builds I checked Dear ImGui and Cyrillic fonts in Project Zomboid 42.23.0 on Intel Arc B580 and NVIDIA GTX 1060. |
| `v1.0.4` automated tests | **[OFFLINE-VERIFIED]** | On Windows I ran 181 `CoreUnitTests` groups, the editor tests and 2,240 motion assertions. I also checked the welcome page in all four themes. |
| Original crafting error | **[LIVE-VERIFIED]** | A dedicated server logged an error when Lua tried to read `getCraftCount`. |
| B42 crafting fix (`v1.0.2+`) | **[OFFLINE-VERIFIED]** | The tracker and game history both counted four successful crafts. Two failed attempts left both counts at four. |
| Lua server and co-op sync | **[OFFLINE-VERIFIED]** | Kahlua ran the scripts from the server ZIP with two simulated clients, covering team updates, respawns, and chapter claims. |
| ZombieBuddy 2.3.4 and ImGui isolation | **[OFFLINE-VERIFIED]** | All four patch targets passed. Both ImGui contexts kept separate fonts and textures in either startup order. |
| Single-player and dedicated Linux server | **[UNVERIFIED]** | I still need to check crafting, claims, saves and reconnects with the full mod list, solo and with two players. |
| Viewpoint 0.1.7.2 live gameplay and Frame Generation | **[UNVERIFIED]** | Startup is verified on Arc B580 and GTX 1060, while extended input, cursor lock, and Frame Generation timings still need live checks. |

## Screenshots

### Themes and settings

The book opens in **Tactile Dark** by default. In **Settings** you can switch to Obsidian, Field Manual or Tactical Slate, reduce motion or turn on **Hide built-in field guide** to see only your own packs. Hiding the guide keeps your progress.

### Inside the book

I captured these screens offline at 1920 × 1080 using the built-in `vanilla_b42` guide, `starter_pack`, simulated progress and a sample based on the game's `MakeJar` recipe.

| Quest graph | Quest details and rewards |
| :---: | :---: |
| ![Kitchen supplies and the two steps that unlock the tool shed](assets/screenshots/en/graph_overview.png) | ![Choose a tool after collecting three items](assets/screenshots/en/quest_modal.png) |

| Item Inspector: How to Craft | Item Inspector: Where to Find |
| :---: | :---: |
| ![Preserving four tomatoes with half a litre of water](assets/screenshots/en/item_inspector_craft.png) | ![Generator floor locations and relative container weights](assets/screenshots/en/item_inspector_loot.png) |

| Editing a pack from the main menu | Import / Export: ZIP and KXQ1 |
| :---: | :---: |
| ![Day One in the main menu editor](assets/screenshots/en/edit_mode.png) | ![Import and export ZIP archives and KXQ1 codes](assets/screenshots/en/import_export.png) |

## Controls

The first time you open the book, you’ll see a page of tips. Press **Esc** to go to your quests. You can reopen the page from **Guide** or **Settings**.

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
> Back up your world and **update the server and all clients together** to `v1.0.4` so everyone has the same quest requirements. Stop if any [checksum](#downloads-and-checksums) differs.

### Players

Don’t enable a manual `Zomboid/mods/KnoxQuest/` copy alongside Steam Workshop item `3865606817`.

1. Install ZombieBuddy 2.3.4+ for Project Zomboid Build 42.23.0 and close the game.
2. Subscribe on [Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3865606817) **or** extract [KnoxQuest-client-v1.0.4.zip](https://github.com/xhthc/knoxquest/releases/download/v1.0.4/KnoxQuest-client-v1.0.4.zip) into `Zomboid/mods/`. For a manual install, check for `KnoxQuest/42/mod.info` directly under that folder. The ZIP includes the fonts.
3. [Check the SHA-256 hash](#downloads-and-checksums) of `KnoxQuest/42/media/java/client/KnoxQuest_Client.jar`. Enable `KnoxQuest` in game and approve the matching JAR when ZombieBuddy asks.
4. Press **F9** in the main menu to browse or edit packs. Load a world to track quests, view loot spawns, and claim rewards.

### Dedicated Linux server

1. Stop the server. Extract [KnoxQuest-server-lua-only-v1.0.4.zip](https://github.com/xhthc/knoxquest/releases/download/v1.0.4/KnoxQuest-server-lua-only-v1.0.4.zip) into its `Zomboid/mods/` directory and enable `KnoxQuest`. The server needs no ZombieBuddy installation.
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

[SHA256SUMS.txt](https://github.com/xhthc/knoxquest/releases/download/v1.0.4/SHA256SUMS.txt) lists the hashes for both ZIPs. Check the extracted client JAR separately before clicking **Approve** in ZombieBuddy (`Get-FileHash -Algorithm SHA256 <path>` in PowerShell or `sha256sum <path>` on Linux).

| v1.0.4 file | Size | SHA-256 |
|---|---|---|
| [Client ZIP](https://github.com/xhthc/knoxquest/releases/download/v1.0.4/KnoxQuest-client-v1.0.4.zip) | `2,007,274 B` | `1f103da5ccacd782ba658f963098a76f00937de36aa25035d72be563e6495b76` |
| [Server ZIP](https://github.com/xhthc/knoxquest/releases/download/v1.0.4/KnoxQuest-server-lua-only-v1.0.4.zip) | `120,717 B` | `a36409ea4112d1486eaf2586a71162f29ab8c3bed3576f926189209048f8de3e` |
| `KnoxQuest_Client.jar` (`ee2fb4b4ff`) | `382,942 B` | `ee2fb4b4fff10097c1c0dca18366091b083022d4ecefe519c0c9cc3c78bdee50` |
| [SHA256SUMS.txt](https://github.com/xhthc/knoxquest/releases/download/v1.0.4/SHA256SUMS.txt) | `197 B` | `bdb3c49b48fb6d75cbf1c2906c833f026e400499786d0a3ddd0a67662e5b2cbe` |

[All releases](https://github.com/xhthc/knoxquest/releases) · [v1.0.3 checksums](https://github.com/xhthc/knoxquest/releases/download/v1.0.3/SHA256SUMS.txt)

## FAQ

<details>
<summary>Servers, existing saves, compatibility and quest packs</summary>

| Question | Answer |
| --- | --- |
| Does the server need ZombieBuddy? | No. The dedicated server can use the Lua-only ZIP. Players need ZombieBuddy with either the Workshop or ZIP install. |
| Is it safe to add mid-wipe or to an existing save? | Live testing on active worlds is still pending. Back up your save and test on a copy first: claim a reward, save, restart, and reconnect before touching your live world. |
| Will editing quests trigger another approval prompt? | No. Quest JSON lives outside the JAR. Changing `KnoxQuest_Client.jar` can trigger another ZombieBuddy approval prompt. |
| Does it work with Project Viewpoint? | On earlier builds I verified startup with Viewpoint 0.1.7.2 on Intel Arc B580 and NVIDIA GTX 1060. Both ImGui startup orders passed offline isolation tests. Settings, keyboard, mouse and camera recapture still need in-game checks. |
| How do I hide or replace the 97-quest guide? | Enable **Hide built-in field guide** in Settings. Bulk claims skip the guide. Clear the checkbox to restore it, or click **Show built-in field guide** if the book is empty. If another pack replaces it, enable **Show replaced packs**. Pack authors can add `"replacesPacks": ["vanilla_b42"]` to `pack.json` or pass `--replace-vanilla` to `new_pack.py`. |
| Does progress survive character death? | Yes, for the same username in the same world. The server keeps completions and reward claims across respawns (verified in simulated multiplayer tests). |

</details>

## Architecture, known issues and docs

- **Client.** ZombieBuddy loads `KnoxQuest_Client.jar` (Java 21 bytecode). Dear ImGui runs on the render thread with its own context and font atlas. The renderer restores the framebuffer and chains GLFW input callbacks, and signals Project Viewpoint when the book opens so it can release the cursor.
- **Server.** Pure Lua validates hand-ins, tracks teams, saves drafts, and grants rewards. World `ModData` stores player records by username, and clients wait for the server's pack catalog before submitting actions.
- **Packs.** The client loads quest graphs, chapter groups, rewards, translations, and `theme.json` from external JSON. Keep quest and reward IDs stable across updates so player progress and claim history stay intact.

**Mixed languages in a pack.** `AUTO` follows the game language. The editor flags Cyrillic text in English fields. If Russian text appears in English mode, check `lang/EN.json` and the pack’s [fallback language](docs/PACK_FORMAT.md#languages-offline-verified). Item and recipe names follow your game language. Press **Ctrl+R** after changing game data.

### Documentation

- Pack authors: [Pack format and editor](docs/PACK_FORMAT.md) · [JSON schemas](schemas/) · [Starter pack](templates/starter_pack_mod/README.md)
- Engine: [Specification](docs/SPEC.md) · [Architecture](docs/ARCHITECTURE.md) · [Design decisions](docs/DECISIONS.md) · [Build 42.23.0 and ZombieBuddy API](docs/API_CONTRACT_ZB_B4223.md)
- Interface: [Design system](docs/DESIGN_SYSTEM.md) · [Motion and reduced motion](docs/MOTION_SPEC.md)
- Source: [Java client](java/) · [Build 42 mod](mod/42/) · [Validation and build scripts](scripts/) · [Artwork and screenshots](assets/)

[MIT license](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md) for Project Zomboid, ZombieBuddy, Dear ImGui / `imgui-java`, Project Viewpoint, and SIL OFL-1.1 fonts.

KnoxQuest is an independent project, written from scratch without FTB code or assets. It has no affiliation with or endorsement from FTB Team (Feed The Beast) or the authors of Knox Inventory and Knox UI.
