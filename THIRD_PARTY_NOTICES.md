# Third-Party Notices & Clean-Room Declaration

## Clean-Room Policy

**KnoxQuest** — *An independent, open-source visual quest book for Project Zomboid Build 42 — inspired by graph-based progression mods like Minecraft's FTB Quests. Not affiliated with or endorsed by FTB Team.*

- **Zero** third-party code, decompiled game code, textures, icons, logos, trademarks, or proprietary fonts are copied into this repository.
- Game binaries (`projectzomboid.jar`, `ZombieBuddy.jar`, LWJGL, `imgui-java`) are **compile-time external dependencies** provided by the local Project Zomboid installation and are never redistributed here.

## External Runtime Dependencies (Not Redistributed)

| Component | License | Notes |
| --- | --- | --- |
| Project Zomboid (Build 42.23.0) | Proprietary (The Indie Stone) | Local game installation only; never committed. |
| ZombieBuddy (2.3.4+) | See upstream repository | Required client-side bytecode loader for `media/java/client/KnoxQuest_Client.jar`. |
| Dear ImGui / `imgui-java` | MIT / Apache-2.0 | Bundled with Project Zomboid Build 42; referenced at compile time only. |

## Font Assets (SIL OFL-1.1 — Local Placement / Release Packaging)

- **Primary UI Font: Inter (SIL OFL-1.1)** — full Latin + Cyrillic (`U+0400..U+04FF`) UI font (see `ADR-004` in `docs/DECISIONS.md` and `mod/42/media/fonts/README.md`).
- **Optional Alternative: Noto Sans (SIL OFL-1.1)** — drop-in Cyrillic alternative if preferred by pack/server owners.
- Unverified font binaries are NEVER committed to git (`*.ttf` / `*.otf` are gitignored). When an official OFL-1.1 release font is bundled in release archives, its full `OFL.txt` license text is shipped alongside it.
