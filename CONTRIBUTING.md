# Contributing to KnoxQuest

Use the [bug report](https://github.com/xhthc/knoxquest/issues/new?template=bug_report.yml) or [feature request](https://github.com/xhthc/knoxquest/issues/new?template=feature_request.yml) form. For exploits and other security issues, follow the [private reporting instructions](SECURITY.md).

## Core Rules

1. **Clean-room only:** Never copy code, assets, textures, fonts, or trademarked names from third-party mods or decompiled game files.
2. **No proprietary binaries or local paths:** Never commit `projectzomboid.jar`, `ZombieBuddy.jar`, `*.jar`, `*.ttf`, `gradle.properties`, `mod_approvals.json`, personal usernames, private IPs, or local filesystem paths.
3. **Engine vs. Quest Pack isolation:** Do not hardcode modpack-specific item IDs, campaign names, or private quests inside the engine. Keep engine code generic and data-driven.
4. **Pure 7-bit ASCII in all `.lua` files:** Project Zomboid's Kahlua runtime requires pure ASCII Lua; place all localized text (EN/RU/etc.) in `Translate/<LANG>/IG_UI.json`.
5. **Kahlua / Lua 5.1 compatibility:** Avoid Lua 5.2+ syntax/APIs (`//`, `goto`, bitwise `&`/`|`, `table.pack`, `string.unpack`).
6. **Performance:** Never scan full player inventories inside `OnPlayerUpdate`.

## Workflow

1. Read `docs/ARCHITECTURE.md`, `docs/SPEC.md`, and `docs/DECISIONS.md` before proposing changes.
2. Run validation before opening a PR:
   ```bash
   python scripts/validate_all.py
   python scripts/test_validate.py
   ```
3. Keep PRs focused and scoped to a single milestone or bug fix.
4. For Java changes, verify offline ZombieBuddy weaving locally before submitting.
