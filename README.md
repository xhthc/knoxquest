# KnoxQuest

> **Status:** Phase 1 — Buildable ImGui vertical slice + offline ZombieBuddy `2.3.4` weaving complete (`[OFFLINE-VERIFIED]`); awaiting live PC #1 GPU/Viewpoint verification (`[UNVERIFIED]`).

**KnoxQuest** — *An independent, open-source visual quest book for Project Zomboid Build 42 — inspired by graph-based progression mods like Minecraft's FTB Quests. Not affiliated with or endorsed by FTB Team.*

Built with a **Hybrid Java/ImGui Client + Pure Lua Authoritative Server** architecture for **Project Zomboid Build 42.23.0+**.

[Читать на русском (README.ru.md)](README.ru.md)

## Key Design Principles

- **Engine vs. Quest Pack separation:** `KnoxQuest` ships only the engine, schemas, default theme, and a tiny 4-node `example_pack`. Server owners and modpack authors drop external JSON packs into `media/data/` without touching Java or rebuilding the client JAR.
- **Zero approval churn:** All quest graphs, layouts, reward tables, and themes live **outside** `media/java/client/KnoxQuest_Client.jar`. Updating quests never changes the client JAR SHA-256 in ZombieBuddy's `mod_approvals.json`.
- **Multiplayer-safe & server-authoritative:** The dedicated server runs **pure Lua** (ZombieBuddy skips `media/java/client/` on dedicated servers automatically). Clients send intents (`claim`, `submit`, `pin`, `draft_save`); the server validates inventory/state, mutates player progress keyed by `username`, and prevents reward duplication.
- **Viewpoint & Intel Arc friendly:** Client UI renders via an isolated Dear ImGui context (`ImGuiImplGl3`) using explicit context and FBO save/restore — never competing with vanilla debug ImGui or Project Viewpoint `0.1.7.2`.

## Repository Layout

- `java/` — Gradle skeleton targeting JDK 21 bytecode (`--release 21`) for `media/java/client/KnoxQuest_Client.jar` and offline ZombieBuddy weaving smoke tests.
- `mod/42/` — Project Zomboid Build 42 mod layout (`mod.info`, `media/data/`, `media/fonts/`, `media/lua/{shared,server,client}/`).
- `schemas/` — JSON Schemas for `theme.json`, chapter groups, chapters, and reward tables.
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
