# Third-Party Notices & Clean-Room Declaration

## Clean-Room Policy

**KnoxQuest** — *An independent, open-source visual quest book for Project Zomboid Build 42 — inspired by graph-based progression mods like Minecraft's FTB Quests (Feed The Beast). Not affiliated with or endorsed by FTB Team or Feed The Beast.*

- **Zero** third-party code, decompiled game code, textures, icons, logos, trademarks, or proprietary fonts are copied into this repository.
- Game binaries (`projectzomboid.jar`, `ZombieBuddy.jar`, LWJGL, `imgui-java`) are **compile-time external dependencies** provided by the local Project Zomboid installation and are never redistributed here.

## External Runtime Dependencies (Not Redistributed)

| Component | License | Notes |
| --- | --- | --- |
| Project Zomboid (Build 42.23.0) | Proprietary (The Indie Stone) | Local game installation only; never committed. |
| ZombieBuddy (2.3.4+) | See upstream repository | Required client-side bytecode loader for `media/java/client/KnoxQuest_Client.jar`. |
| Dear ImGui / `imgui-java` | MIT / Apache-2.0 | Bundled with Project Zomboid Build 42; referenced at compile time only. |
| Project Viewpoint (coexistence) | Third-party mod (not redistributed) | Compatible via isolated `ImGuiContext`, FBO save/restore, chained GLFW callbacks, and Lua popup anchor; zero Viewpoint code or assets copied. |

## Font Assets (SIL OFL-1.1 — Local Placement / Release Packaging)

The client loads local fonts under [ADR-011](docs/DECISIONS.md). Ship each family's complete license and copyright notice beside the unmodified TTF files. The [installation table](mod/42/media/fonts/README.md) gives the filenames. No fonts are tracked in this repository.

- [IBM Plex Sans](https://github.com/IBM/plex/tree/master/packages/plex-sans/fonts/complete/ttf), Regular and SemiBold. Copyright 2017 IBM Corp. Reserved name: Plex. Use the upstream `license.txt`.
- [PT Sans Narrow](https://github.com/google/fonts/tree/main/ofl/ptsansnarrow), [PT Sans](https://github.com/google/fonts/tree/main/ofl/ptsans) and [PT Serif](https://github.com/google/fonts/tree/main/ofl/ptserif). Copyright 2010 ParaType Ltd. Retain the reserved names listed in each `OFL.txt`.
- [Fira Sans](https://github.com/google/fonts/tree/main/ofl/firasans), Regular and Bold. Copyright 2012–2015 The Mozilla Foundation and Telefonica S.A. Include `OFL.txt`.
- [Inter](https://github.com/rsms/inter), Regular. Keep the original `OFL.txt` with the legacy fallback.
