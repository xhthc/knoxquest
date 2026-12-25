# Contributing to KnoxQuest

Thank you for your interest in contributing to **KnoxQuest**!

## Core Rules

1. **Clean-room only:** Never copy code, assets, textures, fonts, or trademarked names from third-party mods or decompiled game files.
2. **No proprietary binaries or local paths:** Never commit `projectzomboid.jar`, `ZombieBuddy.jar`, `*.jar`, `*.ttf`, `gradle.properties`, `mod_approvals.json`, personal usernames, private IPs, or local filesystem paths.
3. **Engine vs. Quest Pack isolation:** Do not hardcode modpack-specific item IDs, campaign names, or private quests inside the engine. Keep engine code generic and data-driven.
4. **Pure 7-bit ASCII in all `.lua` files:** Project Zomboid's Kahlua runtime requires pure ASCII Lua; place all localized text (EN/RU/etc.) in `Translate/<LANG>/IG_UI.json`.
5. **Kahlua / Lua 5.1 compatibility:** Avoid Lua 5.2+ syntax/APIs (`//`, `goto`, bitwise `&`/`|`, `table.pack`, `string.unpack`).
6. **Performance:** Never scan full player inventories inside `OnPlayerUpdate`.

## Workflow

1. Read `docs/INDEX.md`, `docs/SPEC.md`, and `docs/DECISIONS.md` before proposing changes.
2. Run validation before opening a PR:
   ```bash
   python scripts/validate_all.py --update-map
   ```
3. Keep PRs focused and scoped to a single milestone or bug fix.
4. For Java changes, verify offline ZombieBuddy weaving locally before submitting.
