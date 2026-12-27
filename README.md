# KnoxQuest

Press **F9** in Project Zomboid 42.23.0 to open KnoxQuest. Start with Day One or go straight to the chapter you need. The guide has 97 quests across 12 chapters. Three optional tasks take supplies when you submit them. Check the description before you hand anything in.

In the main menu you can browse the book and edit local packs. Load a world to track progress and earn rewards. Settings lets you turn off **Allow in Main Menu** or choose a language. **Auto** follows the game. Hover over an item and hold **Shift** to see its ID. Click it for recipes and loot locations. Right-click if it’s part of a choice.

KnoxQuest is an independent open-source project. Mods such as FTB Quests inspired the graph. FTB Team has no affiliation with KnoxQuest and does not endorse it.

[Read in Russian](README_RU.md)

## Edit a pack

Click the pencil at the bottom right. Choose **+ New Pack** for a blank chapter with one checkmark quest. To start with seven examples, use the [companion template](templates/starter_pack_mod/README.md). On a server you need admin or Questmaster access. Right-click a quest to edit it or empty space to add one. In a loaded world you can generate quests from inventory. Hold Shift to move nodes off the grid. Alt-drag to select several. Ctrl+Z and Ctrl+Y undo and redo up to 100 changes.

In Properties, choose the language you’re writing in. To start a translation, click **+ Add language**, enter a code such as `PL` and press Enter. You can switch languages before clicking **Apply**.

**Ctrl+S** saves local files in the menu and singleplayer. User packs live in `Zomboid/Lua/KnoxQuest/packs/`. Save a copy of the built-in guide or a Workshop pack before distributing edits. In multiplayer Ctrl+S saves a draft. Publish applies it to the world. Only give Questmaster access to authors you trust with reward definitions.

Open **Settings → Import / Export** or **More → Import / Export** in the editor. Put ZIPs in `Zomboid/KnoxQuest/imports/` and click Reload. Exports go to `Zomboid/KnoxQuest/exports/`. Right-click a quest or chapter in the editor to copy a KXQ1 code. See [pack format and controls](docs/PACK_FORMAT.md) for limits and installation on a server.

## Runtime

Install the [book fonts](mod/42/media/fonts/README.md) and restart the game. With no usable font set the book stays in English and disables the language selector.

The Java client uses ZombieBuddy 2.3.4 and an isolated ImGui context. The dedicated server runs Lua and owns progress, eligibility and grants. Packs, translations, settings and themes stay outside the JAR. Changing JSON leaves its SHA-256 unchanged.

[OFFLINE-VERIFIED] Tests cover the loaders, editor model, Kahlua handlers and four patch targets. [UNVERIFIED] Test in a disposable world before updating a shared save. Live networking, mod compatibility and persistence still need in-game checks.

## Repository Layout

- `java/` — Gradle skeleton targeting JDK 21 bytecode (`--release 21`) for `media/java/client/KnoxQuest_Client.jar` and offline ZombieBuddy weaving smoke tests.
- `mod/42/` — Project Zomboid Build 42 mod layout (`mod.info`, `media/data/`, `media/fonts/`, `media/lua/{shared,server,client}/`).
- `schemas/` — JSON Schemas for themes, manifests, groups, chapters, reward tables and emergency items.
- `docs/` — Architecture, spec, verified B42.23.0/ZB 2.3.4 API contract, design system, pack format, ADRs, and phase status (`docs/INDEX.md`).
- `scripts/` — Open-source-safe validation (`validate_all.py`), review packet generator (`make_review_packet.py`), and local deploy template (`dev_deploy.ps1.example`).

## Check the repository without game files

```bash
python scripts/validate_all.py
```

## Build with PZ 42.23.0 and ZombieBuddy 2.3.4

1. Copy `gradle.properties.example` to `gradle.properties` (gitignored) or set `PZ_INSTALL_DIR` and `ZOMBIEBUDDY_JAR`.
2. See [`java/README.md`](java/README.md) for Gradle and offline weaving test commands.
3. Run `powershell -ExecutionPolicy Bypass -File scripts/package_release.ps1 -FontsDir <font-directory>` with the eight fonts and five OFL texts listed in `scripts/fonts.sha256`. The helper checks the hashes, builds and tests the JAR, and writes the client ZIP, Lua-only server ZIP and `SHA256SUMS.txt` under `build/release/`. Extract the matching ZIP into each machine’s `Zomboid/mods/`. The `KnoxQuest` folder is also the mod payload for Workshop staging.

## Documentation

Start at [`docs/INDEX.md`](docs/INDEX.md).

## License

MIT — see [`LICENSE`](LICENSE) and [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
