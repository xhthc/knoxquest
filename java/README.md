# KnoxQuest Java Client (`KnoxQuest_Client.jar`)

Client-only ZombieBuddy `2.3.4+` module targeting Project Zomboid Build `42.23.0`.

## Toolchain Conventions (Verified Locally)

- **Game JRE:** Project Zomboid Build `42.23.0` bundles Zulu OpenJDK `25.0.5.1`.
- **Bytecode Target:** Compile with `--release 21` (`UTF-8`) for broad Build 42 JRE compatibility (matches existing local ZB `2.3.4` mods).
- **Artifact Output:** `mod/42/media/java/client/KnoxQuest_Client.jar` (gitignored; never commit built JARs).
- **Dedicated Server Behavior:** ZombieBuddy `2.3.4` (`JavaModInfo.validateAndCreate`) automatically skips any `javaJarFile` whose path contains `media/java/client/` when running on a dedicated server.

## Local Build Prerequisites

Configure paths via either:
1. Copy `../gradle.properties.example` to `../gradle.properties` (gitignored), **or**
2. Set environment variables `PZ_INSTALL_DIR` and `ZOMBIEBUDDY_JAR`.

## Commands

Recommended one-command build, pure-Java unit tests, deterministic JAR + SHA-256, and real offline ZombieBuddy `2.3.4` weaving test:
```powershell
powershell -ExecutionPolicy Bypass -File scripts/build_java.ps1
```

Or with Gradle installed locally:
```bash
gradle -p java coreUnitTests
gradle -p java jar
gradle -p java offlineWeaveTest
```

> **Phase 1 Status (`[OFFLINE-VERIFIED]`):** Compiles with `--release 21`, runs pure-Java `CoreUnitTests` (zero PZ JARs), builds deterministic `mod/42/media/java/client/KnoxQuest_Client.jar` (zero JSON packed inside), and verifies real `PatchEngine.applyPatches("io.github.xhthc.knoxquest", cl)` against local `projectzomboid.jar` + `ZombieBuddy.jar`.
