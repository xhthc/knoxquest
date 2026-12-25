# Third-Party Notices & Clean-Room Declaration

## Clean-Room Policy

**QuestBook** is an original, clean-room quest graph engine for Project Zomboid Build 42.

- Inspired conceptually by graph-based progression books in sandbox games.
- **Zero** third-party code, decompiled game code, textures, icons, logos, trademarks, or proprietary fonts are copied into this repository.
- Game binaries (`projectzomboid.jar`, `ZombieBuddy.jar`, LWJGL, `imgui-java`) are **compile-time external dependencies** provided by the local Project Zomboid installation and are never redistributed here.

## External Runtime Dependencies (Not Redistributed)

| Component | License | Notes |
| --- | --- | --- |
| Project Zomboid (Build 42.23.0) | Proprietary (The Indie Stone) | Local game installation only; never committed. |
| ZombieBuddy (2.3.4+) | See upstream repository | Required client-side bytecode loader for `media/java/client/QuestBook_Client.jar`. |
| Dear ImGui / `imgui-java` | MIT / Apache-2.0 | Bundled with Project Zomboid Build 42; referenced at compile time only. |

## Bundled / Planned Font Assets (OFL-1.1 Placeholder)

- **UI Font (TBD — e.g. Inter or Noto Sans with Cyrillic `U+0400..U+04FF`)**
  - Status: Pending selection (see `docs/DECISIONS.md` and `mod/42/media/fonts/README.md`).
  - Requirement: Must be licensed under **SIL Open Font License 1.1 (OFL-1.1)** or Apache-2.0.
  - When a font is bundled in release archives, its full `OFL.txt` / license text will be recorded here and shipped alongside the mod.
