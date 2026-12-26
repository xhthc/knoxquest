# KnoxQuest

KnoxQuest is an independent, open-source quest book for Project Zomboid 42.23.0. Press **F9** to open the book. Start with Day One or browse the other chapters. The vanilla guide has 97 quests across 12 chapters. Three optional hand-ins consume supplies. Their descriptions tell you what you give up.

The graph takes inspiration from mods such as FTB Quests. KnoxQuest has no affiliation with or endorsement from FTB Team.

[Read in Russian](README_RU.md)

## Edit a pack

Open the pencil in singleplayer or sign in as an admin or Questmaster. Right-click a node to edit its properties. Right-click the canvas to add quests or import your inventory. Shift disables snapping. Alt-drag selects multiple nodes. Ctrl+Z and Ctrl+Y keep 100 changes.

**Ctrl+S** updates the local pack in singleplayer. In multiplayer it saves a draft. Publish applies it to the world. Only give Questmaster access to authors you trust with reward definitions. Read [pack format and controls](docs/PACK_FORMAT.md) before editing a shared world.

## Runtime

The Java client uses ZombieBuddy 2.3.4 and an isolated ImGui context. The dedicated server runs Lua and owns progress, eligibility and grants. Packs, translations, settings and themes stay outside the JAR. Changing JSON leaves its SHA-256 unchanged.

[OFFLINE-VERIFIED] Tests cover the loaders, editor model, Kahlua handlers and four patch targets. [UNVERIFIED] Test in a disposable world before updating a shared save. Live networking, mod compatibility and persistence still need in-game checks.

## Repository Layout

- `java/` — Gradle skeleton targeting JDK 21 bytecode (`--release 21`) for `media/java/client/KnoxQuest_Client.jar` and offline ZombieBuddy weaving smoke tests.
- `mod/42/` — Project Zomboid Build 42 mod layout (`mod.info`, `media/data/`, `media/fonts/`, `media/lua/{shared,server,client}/`).
- `schemas/` — JSON Schemas for themes, manifests, groups, chapters, reward tables and emergency items.
- `docs/` — Architecture, spec, verified B42.23.0/ZB 2.3.4 API contract, design system, pack format, ADRs, and phase status (`docs/INDEX.md`).
- `scripts/` — Open-source-safe validation (`validate_all.py`), review packet generator (`make_review_packet.py`), and local deploy template (`dev_deploy.ps1.example`).

## Quickstart (Open-Source Checks — No Game Files Needed)

```bash
python scripts/validate_all.py
```

## Local Java Build (Requires Local PZ 42.23.0 + ZombieBuddy 2.3.4)

1. Copy `gradle.properties.example` to `gradle.properties` (gitignored) or set `PZ_INSTALL_DIR` and `ZOMBIEBUDDY_JAR`.
2. See [`java/README.md`](java/README.md) for Gradle and offline weaving test commands.

## Documentation

Start at [`docs/INDEX.md`](docs/INDEX.md).

## License

MIT — see [`LICENSE`](LICENSE) and [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
