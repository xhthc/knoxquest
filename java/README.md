# QuestBook Java Client (`QuestBook_Client.jar`)

Client-only ZombieBuddy `2.3.4+` module targeting Project Zomboid Build `42.23.0`.

## Toolchain Conventions (Verified Locally)

- **Game JRE:** Project Zomboid Build `42.23.0` bundles Zulu OpenJDK `25.0.5.1`.
- **Bytecode Target:** Compile with `--release 21` (`UTF-8`) for broad Build 42 JRE compatibility (matches existing local ZB `2.3.4` mods).
- **Artifact Output:** `mod/42/media/java/client/QuestBook_Client.jar` (gitignored; never commit built JARs).
- **Dedicated Server Behavior:** ZombieBuddy `2.3.4` (`JavaModInfo.validateAndCreate`) automatically skips any `javaJarFile` whose path contains `media/java/client/` when running on a dedicated server.

## Local Build Prerequisites

Configure paths via either:
1. Copy `../gradle.properties.example` to `../gradle.properties` (gitignored), **or**
2. Set environment variables `PZ_INSTALL_DIR` and `ZOMBIEBUDDY_JAR`.

## Commands

With Gradle installed locally:
```bash
gradle -p java jar
gradle -p java offlineWeaveTest
```

Or directly with JDK `javac` / `jar` (no Gradle required during Phase 0/1 bring-up):
```powershell
javac --release 21 -encoding UTF-8 -cp "$env:PZ_INSTALL_DIR\projectzomboid.jar;$env:ZOMBIEBUDDY_JAR" -d java\build\classes java\src\main\java\io\github\questbook\QuestBookMarker.java
jar --create --date=2026-01-01T00:00:00Z --file mod\42\media\java\client\QuestBook_Client.jar -C java\build\classes .
```

> **Phase 0 Note:** No `@Patch` hooks or UI rendering code exist yet. `QuestBookMarker.java` and `OfflineWeaveSmokeTest.java` are intentionally minimal placeholders.
