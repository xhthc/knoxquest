# Architecture Decision Records (ADRs)

All major architectural choices are recorded here. Do not silently reverse an ADR without adding a superseding entry.

---

## ADR-001: Hybrid Java/ImGui Client + Pure Lua Authoritative Server
- **Status:** Accepted
- **Context:** Pure Lua/ISUI struggles with smooth pan/zoom DAG rendering of 100–600+ nodes, while running Java on dedicated servers complicates deployment and requires server-side ZombieBuddy setup.
- **Decision:** Build the UI canvas and texture bridge in a client-only ZombieBuddy `2.3.4+` JAR (`media/java/client/KnoxQuest_Client.jar`) using PZ Build 42's bundled Dear ImGui (`imgui-java`), and keep all authoritative progression, validation, persistence, and reward logic in pure Lua (`media/lua/{shared,server}/`).
- **Consequences:** Dedicated servers automatically skip the client JAR (`JavaModInfo.validateAndCreate` skips `media/java/client/`). Client sends intents only; server prevents dupes and owns `ModData` keyed by `username`.

## ADR-002: External JSON Quest & Theme Data Outside Client JAR
- **Status:** Accepted
- **Context:** ZombieBuddy enforces SHA-256 approval of client JARs via `mod_approvals.json`. Packing quests, layouts, or themes inside the JAR would force players to re-approve the JAR after every quest tweak.
- **Decision:** Keep all `theme.json`, `chapter_groups.json`, `chapters/*.json`, and `reward_tables/*.json` files outside `KnoxQuest_Client.jar` under `media/data/` (and in external Quest Pack mods).
- **Consequences:** Zero approval churn when editing quests or themes; enables live hot-reload and Edit Mode (`draft -> publish`).

## ADR-003: Engine vs. Content Pack Isolation
- **Status:** Accepted
- **Context:** Public open-source contributors and third-party server owners need a clean, modpack-agnostic engine without hardcoded modded item IDs or private server campaigns.
- **Decision:** Keep the `KnoxQuest` repository strictly generic (engine + JSON schemas + default theme + minimal vanilla `example_pack`). Private or modpack-specific quest trees live in separate external companion quest packs.
- **Consequences:** Clean CI validation without external mods; easy adoption by any PZ B42 community.

## ADR-004: Trademark-Safe Public Name, Package, License & Primary Font
- **Status:** Accepted. ADR-011 supersedes the font choice only.
- **Context:** Public release requires a clean, trademark-safe identity, an unambiguous permissive license, and a Cyrillic-capable SIL OFL-1.1 UI font without bundling unverified font binaries.
- **Decision:**
  - **Public name & Mod ID:** `KnoxQuest`
  - **Repository slug:** `xhthc/knoxquest`
  - **Java package:** `io.github.xhthc.knoxquest`
  - **Client JAR:** `mod/42/media/java/client/KnoxQuest_Client.jar`
  - **License:** `MIT` (see `LICENSE`)
  - **Primary Cyrillic UI font:** `Inter` (SIL OFL-1.1), with `Noto Sans` (SIL OFL-1.1) documented as an optional alternative. Font `.ttf` placement under `mod/42/media/fonts/` is documented only; do NOT commit or bundle unverified font binaries in git.
  - **Attribution / non-affiliation:** State explicitly in `README.md` and `THIRD_PARTY_NOTICES.md` that KnoxQuest is independent, inspired by graph-based progression mods like Minecraft's FTB Quests, and not affiliated with or endorsed by FTB Team.
- **Consequences:** Finalized clean-room identity across all code, docs, schemas, and ZombieBuddy metadata prior to Phase 1 coding.

## ADR-005: Isolated ImGui Context & Viewpoint 0.1.7.2 / ArcFrame Coexistence
- **Status:** Accepted (Static Audit Verified; Live GPU Verification Pending in Phase 1)
- **Context:** Vanilla PZ 42.23.0 only initializes `Display.imGuiGl3` / `Display.imGuiGlfw` in `-debug` mode (`Core.isImGui()`). Project Viewpoint `0.1.7.2` runs its own isolated `ImGuiContext` + `ImGuiImplGl3("#version 130")` inside `Display.update()` `@OnEnter` (RenderThread) with explicit context + FBO save/restore and chained `glfwSetCharCallback`. DeadCountyNights and ArcFrame do not use ImGui.
- **Decision:** KnoxQuest creates its own isolated `ImGuiContext` + `ImGuiImplGl3("#version 130")` on the RenderThread (`Display.update` `@OnEnter`), NEVER installs `ImGuiImplGlfw`, chains `GLFW.glfwSetCharCallback`, strictly saves/restores `ImGui.getCurrentContext()` and `GL_DRAW_FRAMEBUFFER_BINDING` (binding FBO `0` during draw + calling `ImGui.freeDrawData`), and coordinates cursor unlock / input gating cleanly with PZ and Viewpoint `FP.cursorMode()`.
- **Consequences:** Zero competition with Viewpoint `SettingsWindow`, vanilla debug ImGui, DeadCountyNights `AfterHudless`, or ArcFrame compute barriers on Intel Arc B580 and GTX 1060 6GB.

**Phase 5.2 note [OFFLINE-VERIFIED]:** B42 reuses a mutable Java context wrapper. Save the native pointer by value, retain a private KnoxQuest handle and restore the shared wrapper as well as native state. See [the bytecode and two-order native test](API_CONTRACT_ZB_B4223.md#35-adr-005-phase-52-context-and-font-isolation-offline-verified).

## ADR-006: Root-Package `@Patch`/`@LuaClass` Entrypoints & Non-Invasive Lua Modal Anchor
- **Status:** Accepted (`[OFFLINE-VERIFIED]` in Phase 1; runtime live check `[UNVERIFIED]`)
- **Context:** Real offline ZombieBuddy `2.3.4` weaving (`PatchEngine.applyPatches`) proved that ZB only scans classes directly inside the exact `javaPkgName` (`io.github.xhthc.knoxquest`) and skips subpackages for both `@Patch` and `@Exposer.LuaClass`. Additionally, `Display.update()` delegates to `Display.update(boolean)`, and Viewpoint `0.1.7.2` unlocks FPS mouse look via `GamePopups.up()` inspecting `UIManager.getUI()` for recognized Lua popup `Type` names.
- **Decision:**
  1. Place thin `@Patch` classes (`Patch_DisplayUpdate`, `Patch_MouseUpdate`, `Patch_KeyboardState`) and `@Exposer.LuaClass` (`KnoxQuestBridge`) directly in `io.github.xhthc.knoxquest`, delegating all logic into `core/`, `runtime/`, and `ui/`.
  2. Bind `Patch_DisplayUpdate` strictly to `org.lwjglx.opengl.Display.update(boolean)` (`strictMatch = true` + `@Patch.Argument(0) boolean processMessages`, no `@OnExit` or `displayUpdateDepth` counter) because `RenderThread` calls `Display.update(true)` directly (non-recursive) and ZB `2.3.4` `strictMatch = true` with 0-arg advice skips `(Z)V`.
  3. Use a tiny transparent Lua `ISPanel` anchor (`mod/42/media/lua/client/KnoxQuest_Bridge.lua`, `Type = "ISLiteratureUI"`) toggled from `KnoxQuestBridge.isOverlayOpen()` to unlock/relock Viewpoint's FPS cursor cleanly without touching `Viewpoint.jar` (note: in MP servers without `KnoxQuest` in `Mods=`, client Lua is skipped; a pure-Java MainThread fallback is tracked for post-F9 live verification).
- **Consequences:** Clean offline weaving (`3/3` targets, `0` errors), zero Viewpoint bytecode coupling, and clean separation between pure-Java core (CI-testable without PZ JARs) and PZ runtime glue.

**Phase 5.1 note [OFFLINE-VERIFIED]:** Keep the bridge in the root package and use `@Exposer.LuaClass` without an alias. ZombieBuddy 2.3.4 `Exposer.exposeClassNow` treats the explicit simple name as a rename and removes the very same Lua key. Check the global and its methods after `Exposer.afterExposeAll()` in the offline smoke test. See [the bytecode and regression check](API_CONTRACT_ZB_B4223.md#2-zombiebuddy-234-modinfo-package-discovery--server-skip-contract-offline-verified).

## ADR-007: Pack registry and preview [OFFLINE-VERIFIED]

Phase 2 reads every eligible `media/data/packs/*/pack.json`. Priority controls order only. Unique IDs prevent collisions in progress and camera memory. Dependencies and links target quests within one pack. `SnapshotStore` implements `ProgressStore` for local preview and publishes immutable snapshots on the RenderThread. Phase 3 adds trackers; Phase 4 owns server validation and grants [UNVERIFIED].

## ADR-008: MP modal signal [OFFLINE-VERIFIED]

Extend ADR-006 with a gated `UIManager.isModalVisible()Z` exit patch. The vanilla caller audit and exact ASM check are recorded in [the API contract](API_CONTRACT_ZB_B4223.md#5-phase-2-client-only-mp-cursor-decision). Keep the Lua popup anchor. SP, closed overlays, clients without Viewpoint and sessions without a player preserve the vanilla result. Cursor recapture in live MP remains [UNVERIFIED].

## ADR-009a: Chapter input and client settings [OFFLINE-VERIFIED]

Record press coordinates in a bounded queue and forward the original GLFW mouse callback. Poll held state only for dragging and visual feedback. Keep the four existing patches. Store display preferences in the cache, preserving legacy HUD coordinates. Leave progress, camera memory, pins and history session-local. Timer metadata and emergency items remain previews until authoritative checks exist [UNVERIFIED].

## ADR-009: Server sync and pack discovery [OFFLINE-VERIFIED]

The Phase 2 input decision formerly numbered 009 is preserved as 009a. Supersede its session-local progress rule for acknowledged sessions. SP calls the same Lua handler as MP. Bind identity to the command sender, preflight rewards and consumables, reserve claims before side effects, and never retry an uncertain payout automatically. PZ exposes no cross-save transaction for inventory and global ModData. Keep the JAR optional on the server.

The RenderThread owns the book. Exchange immutable values through concurrent queues, apply incoming batches on that thread and publish snapshots atomically. Until a fresh handshake, disable mutations even when the client Lua never loads. See [the audit](API_CONTRACT_ZB_B4223.md#6-phase-3-server-and-transport-audit-offline-verified) [OFFLINE-VERIFIED].

Discover active companion mods without editing the engine. Since the Lua directory API only lists files, publish pack IDs in `index.json` at each packs root or use the lowercase mod ID as the single directory name. The client can also report folder names at login. The server checks its active mod list, restricts IDs, reads its own manifest and rechecks requirements before rebuilding the registry. Never accept definitions or file paths from clients. Keep IDs unique across packs; priority determines ordering. Pack text falls back from the requested language to pack English, engine translations and finally the key.

[UNVERIFIED] Verify native SP and MP delivery, character changes, long-running saves and coexistence with other timed action wrappers.

## ADR-010: Team membership, claims and cooldowns [OFFLINE-VERIFIED]

Supersede the timer preview rule in ADR-009a for acknowledged sessions. Keep ADR-009's Lua authority, scalar bridge and fail-closed reservations. The installed [membership and time APIs](API_CONTRACT_ZB_B4223.md#7-phase-4-membership-and-clock-audit-offline-verified) support this without a dedicated-server JAR or a new patch.

`ModData.getOrCreate('KnoxQuest_State').teams` maps generated IDs to owner, roster, invitations, `taskProgress`, `completedQuests`, stages and ledgers. Resolve every actor from the command sender. A join merges counts by maximum and flags by union. Recheck complementary tasks and invalidate cached tracker indexes. A departure copies completed progress, permanent quest progress and team reservations back to the username, including offline members. Unfinished repeatable tasks stay with the original team or its owner on disband. Copying that partial progress would let a player reuse the same submission in later cycles. Keep one personal ledger: move it between the solo record and `team.playerClaims[username]`. Never rely on Lua table aliasing across a save. Crate ownership, uncertain personal grants, title unlocks, active title and emergency deadlines stay with the username.

Reserve every key before the first grant. The root quest reward determines distribution, including table choices and crates. Reserve `team.claimedTeamRewards[questId:rewardId]` for a shared reward and the sender's pending key otherwise. Keep uncertain reservations blocked. Do not copy unclaimed shared redemption rights when a team splits. Publish progress to teammates but never broadcast a personal claim, inventory hint or profile to another player.

A saved team without a shared claim ledger cannot grant rewards or admit new members. Only new and pre-team solo records may initialize that history. Require explicit server rechecks for passive conditions in repeatable quests to prevent payouts driven by the clock alone. Use direct prerequisite completions for unlocks on both sides.

Use the persisted maximum of server epoch milliseconds to resist backward clock changes. Daily and weekly are rolling intervals, not calendar boundaries. Take the longest applicable delay. Extend the deadline on each claim so a last-second claim cannot immediately pay again. Merge overlapping windows using the earliest completion and latest deadline. A numeric reservation blocks any completion before its deadline, even after switching teams. Permanent and uncertain reservations never expire. Reset only the elapsed quest's task counts and current completion, on the next context access or travel sample. The UI extrapolates whole seconds with `System.nanoTime()` and never supplies a timestamp.

[OFFLINE-VERIFIED] Installed Kahlua with mocked players covers late claims, overlapping windows, splits before completion, owner changes, missing metadata, offline removals, failure after partial payout, title selection, clock rollback and emergency cooldowns. The harness checks `KahluaTableImpl.canSave` and rebuilds nested tables without aliases. Core tests cover immutable profiles, intent strings and countdown boundaries.

[UNVERIFIED] This is not a disk transaction or a live multiplayer test. A system clock jump forward can advance deadlines. Check clock maintenance, world saves, packet delivery, native UI capture and grants with two clients before release.

## ADR-011: Book typography and preset migration [OFFLINE-VERIFIED]

Supersede ADR-004's single Inter weight. Keep the name, package, license, isolated renderer and server authority unchanged. The owner selected the inventory surfaces from study D and the condensed headings from study C. `knox_native` uses PT Sans Narrow Bold and IBM Plex Sans Regular/SemiBold. The [font directory](../mod/42/media/fonts/README.md) lists the optional faces for the other presets and the license files to ship.

Build the available font sets once in the private ImGui context. Share identical sets. Measure and draw with the same baked face. A missing heading uses the body bold face. A missing body pair uses the first complete pair in Settings order. A legacy installation can still use Inter Regular. With no usable pair or Inter, show the English interface and an ASCII warning. Preserve the saved language. Keep font files, licenses, themes and preferences outside the client JAR.

The old default `ftb_classic` with `bezier` becomes `knox_native` with the new default `orthogonal`. The old file has no way to distinguish the default from an explicit choice of that same pair. `knox_atlas` becomes `knox_native` and `blueprint` becomes `tactical_slate`. Preserve other saved edge choices. Read the migration in memory and write it on the next settings save. Selecting `ftb_tactile` starts with curved edges. Players can override the edge style after selecting a preset.

[UNVERIFIED] Check the first book opening, input focus, texture readiness and GPU cost in a live world. Native framebuffer tests do not establish game or FrameGen behavior.

## ADR-012: Full-height book, task order and exclusive branches [OFFLINE-VERIFIED]

Keep ADR-011's eight font files and four presets. New profiles use hover labels and an opaque canvas. Preserve saved `auto`, `always` or `hover`, including an old default saved as `auto`. The old file cannot identify how that value was chosen. A hidden legacy HUD maps to `hidden`. The 254 px chapter rail and 38 px action rail replace both horizontal strips. Only the canvas accepts transparency. Text uses an opaque backing over patterns and world scenery. Adjust pack colors toward black or white until the text reaches 4.5:1 on its actual surface.

The gift opens a list. A row sends one `claim_reward`, with a one-based option for a choice. Drop presses when a server reply moves a payout between frames. Clear selections on successful reload. Only explicit bulk collection sends `claim_all`. It skips choices and preserves the existing overflow behavior. Suppressing automatic claims applies to the sender whose action would trigger a grant and leaves manual claims available. Before the first preference sync, defer automatic grants triggered by passive events. Sync checks the current definitions, eligibility and reservations again.

In a sequence, each unfinished required task blocks everything after it. Optional tasks can be earned later. One observed action advances at most one required step in that sequence. Each completed direct child occupies one slot under every capped parent, even for an alternative dependency. Keep completed children and their claim ledgers. Exclude remaining siblings from completion totals and deny progress. Reject conflicting joins before changing membership, including cases where complementary task counts would complete too many children. Expiring a child releases its slot; expiring the parent alone does not. Reopening a branch does not refund a submission or erase reservations.

Existing saves can contain more completed children than the current pack allows. Keep their completion and claim records. Allow a join only if its projected count is at most the greatest of the configured cap and the two pre-join counts of active children. This lets a legacy player join an empty team without losing progress or opening another branch.

The main thread owns SP speed changes. Remember only a nonzero speed the book paused. While that pause is active, drain intents on `OnTickEvenPaused` for the same living player. Restore the original speed only if the speed is still zero. MP clients and servers skip speed access. [UNVERIFIED] Check other mods that manage pauses, local chat and cursor focus in a live world.

## ADR-013: Edit mode, publication and the vanilla guide [OFFLINE-VERIFIED]

Supersede ADR-003's bundled example and ADR-009's ban on client definitions for authenticated editor commands only. Keep the four patch targets and Lua authority. The installed guide is `vanilla_b42`. The old demo is a test fixture. It has distinct quest IDs, so existing completions do not unlock the new guide.

Clone one pack into `EditSession`. The inspector edits a detached copy. Commit one reversible change per Apply, drag or import, retaining 100 states. Use `PackLoader` to check the edited document with the other packs. SP writes only under local mods. Export uses a separate cache folder. Never turn a network reply into a file write. Atomic replacement covers one file at a time; a process crash can leave a mixed revision.

Admin or SP controls `KnoxQuest_State.questmasters` by authenticated username. Reserve `questmasters` and `packRevision` alongside `teams` and migrate older player records with those names. An editor can author rewards, view progress and test solo quests. Reset retains reservations. Recheck authorization on each command and validate the full registry before replacing live definitions.

Keep unpublished data out of the known `KnoxQuest_State` table. B42's `GlobalModDataRequestPacket.parse` calls `GlobalModData.receiveRequest` at offset 5. The latter looks up the requested name at offset 7 and serializes the table at 128. Use a separate world table with an unadvertised UUID suffix for drafts by pack and author, publications and the bounded activity log. This reduces exposure through the known tag. It provides no protection against code running on the server or disclosure of the other tag. Rebuild the registry on world load. Only the author's saved token and the current base revision allow publication. A successful publish increments the global revision, broadcasts definitions and refreshes connected players. Transfer strings in numbered chunks to stay within the game's string limits.

The client correlates save acknowledgements with a transfer UUID. A stale acknowledgement cannot mark later edits clean. Stage the published documents by revision and wait for the full count from the server before installing the new catalog. Commands retain the revision displayed when the player chose an action. Reject stale actions before consuming inventory or choosing a table entry. The SP writer tracks replaced and newly created files until the server confirms the reload. Roll back on explicit rejection.

[UNVERIFIED] Confirm actual SP file visibility, MP delivery and persistence across a dedicated server restart. Test concurrent saves, interrupted uploads and simultaneous grants with two clients before release.

## ADR-014: Pack visibility and team updates [OFFLINE-VERIFIED]

Keep the complete catalog on both sides. A client can hide `replacesPacks` targets from its book and exclude them from `claim_all`. The server still chooses eligible rewards from its own definitions, validates each claim and reserves the keys before delivery. A display preference cannot disable another player's trackers or change the world's publication.

[OFFLINE-VERIFIED] In 1.0.3, `hideVanilla` defaults to false. When set, the client excludes `vanilla_b42` before evaluating replacements, even if the book becomes empty. The safeguard against hiding all remaining packs and `showReplacedPacks` apply only to automatic replacements. Settings stays available.

Send the online picker on sync and refresh it when Teams opens. Only new invitations carry a sender notification. Pending invitations remain in snapshots across reconnects. Team expiry sends a reset for each expired quest, then one snapshot per online member for the whole batch. The snapshot restores surviving reservations and separates the new cycle's updates from late resets. Server reservations follow ADR-010.

## ADR-015: Large bilingual drafts and client item inspection [OFFLINE-VERIFIED]

An edited 624-quest companion needs 1,074,133 UTF-16 units with indentation and 628,263 in compact JSON. Keep ADR-013's sorted, indented files on disk. Send sorted compact JSON in MP, preserving both dictionaries and array order. Limit each document to 1,048,576 units on both sides. Retain the 6,000-unit chunk cap, transfer timeout, authenticated editor gate and revision checks. Accept `location` and `orGroup` as text metadata without changing gameplay.

The client owns item information. Read recipe scripts and Lua distribution tables on the default Lua thread after an item request. The renderer reads the resulting session data and retains the existing sprite cache. Reset on menu entry, game start and disconnect. The inspector does not send game commands or evaluate crafting scripts.

[UNVERIFIED] Larger publications can increase server memory and transfer time. Test a coordinated client and server update before publishing large packs in a live world.

## ADR-016: Game language and pack dictionaries [OFFLINE-VERIFIED]

Supersede the language order in ADR-009 and the two-dictionary assumption in ADR-015. Keep the existing top-level document fields and allow an object per validated language code. Older EN/RU drafts keep their shape. The renderer resolves pack keys against the active code, pack default, English and the first translation in code order. Authors edit one language at a time. The editor never writes fallback text into an empty translation merely because the author opened a field.

Use the existing mouse update hook for game state. `Translator.getLanguage()` can initialize global state. Keep that call off the RenderThread and keep the preview setting local. See [the bytecode audit](API_CONTRACT_ZB_B4223.md#12-pass-a-language-menu-and-atlas-bounds-offline-verified).

### ADR-016, Pass B: Motion integration, main menu editor and PackTransfer [OFFLINE-VERIFIED]

Extend the dictionary contract above to local user files and portable content. Keep one FX layer per atlas. Use the existing render context, theme, input queues and four hooks. Snapshot transitions drive effects. Reduced motion snaps springs and suppresses transients and countdowns.

Extend ADR-013 to allow local authoring with no player, no MP client and menu access enabled. Recheck the session and privileges before handling edits. Keep world actions behind the server handshake. Publish new MP pack IDs only after an administrator saves and publishes a validated draft. Existing packs retain the Questmaster rules. A received publication lives in memory on the client.

Keep private MP imports in `KnoxQuest/drafts/` outside the gameplay index. Apply server-approved disk IDs and published definitions together at one revision. Retain the last valid book during a failed reload within the session. Discard it on disconnect so a local read failure cannot expose the previous server's definitions in the menu.

Use the case-sensitive fallback described in [the storage audit](API_CONTRACT_ZB_B4223.md#13-user-files-on-b42230-offline-verified). Keep the user index separate from mod discovery hints. Reject redirected writes and Workshop paths. Translate archives into validated documents in memory, then let the same pack writer derive the destination file names. A replacement keeps a backup directory; an import publishes its index last. See [the transfer contract](PACK_FORMAT.md#local-packs-and-transfers-offline-verified).

## ADR-017: Default book theme [OFFLINE-VERIFIED]

Version 1.0.4 supersedes ADR-011's default for new profiles. The shipped `theme.json` selects Tactile Dark (`ftb_tactile`) with `bezier` edges. Settings lists it first. Both Tactile Dark and Obsidian keep their saved IDs (`ftb_tactile` and `knox_native`). Preset names come from `IG_UI.json`. The other three presets still start with `orthogonal` edges.

Use the configured preset when `prefs.json` or its `themePreset` key is missing. Honor a saved edge style independently. Keep ADR-011's three legacy mappings, including the `ftb_classic` and `bezier` pair. A subsequent save writes the current ID so that the migration runs only once.
