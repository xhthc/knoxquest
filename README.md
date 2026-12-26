# KnoxQuest

> **Status:** Phase 2.6.2. The fullscreen quest book and four ZombieBuddy 2.3.4 patch targets passed offline checks. Live Viewpoint and GPU checks are pending. The preview changes no inventory or server state.

**KnoxQuest** — *An independent, open-source visual quest book for Project Zomboid Build 42 — inspired by graph-based progression mods like Minecraft's FTB Quests. Not affiliated with or endorsed by FTB Team.*

Built with a **Hybrid Java/ImGui Client + Pure Lua Authoritative Server** architecture for **Project Zomboid Build 42.23.0+**.

[Читать на русском (README.ru.md)](README.ru.md)

## Key Design Principles

- **Content packs:** The vanilla example has 22 quests in five chapters. Add [JSON packs](docs/PACK_FORMAT.md) under `media/data/packs/` and press Ctrl+R to reload.
- **Zero approval churn:** All quest graphs, layouts, reward tables, and themes live **outside** `media/java/client/KnoxQuest_Client.jar`. Updating quests never changes the client JAR SHA-256 in ZombieBuddy's `mod_approvals.json`.
- **Multiplayer plan:** ZombieBuddy skips `media/java/client/` on dedicated servers. Future Lua handlers will validate player intents and own persistence and payouts.
- **Viewpoint & Intel Arc friendly:** Client UI renders via an isolated Dear ImGui context (`ImGuiImplGl3`) using explicit context and FBO save/restore — never competing with vanilla debug ImGui or Project Viewpoint `0.1.7.2`.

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
