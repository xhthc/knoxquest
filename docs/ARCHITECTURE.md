# KnoxQuest architecture

## Runtime boundaries [OFFLINE-VERIFIED]

The Project Zomboid 42.23.0 client runs the book in `KnoxQuest_Client.jar`. ZombieBuddy 2.3.4 skips `media/java/client/` on a dedicated server. The server runs Lua and reads its own packs. Singleplayer calls the same server handler locally. The [API audit](API_CONTRACT_ZB_B4223.md) distinguishes installed signatures from runtime observations.

```text
RenderThread: FieldAtlas -> LiveProgressStore intents
                                | pollIntent()
MainThread:   client Lua -> sendClientCommand / SP direct call
                                |
Server Lua:   ServerNet -> ServerState, ServerTeams, ServerEditor, Trackers -> ModData
                                | sendServerCommand / SP local reply
MainThread:   client Lua -> KnoxQuestBridge.receive(type, data)
                                |
RenderThread: drain replies -> publish immutable RenderSnapshot -> draw
```

Each session owns two concurrent queues of scalar values. Disconnect replaces the queues. Lua joins multipart snapshots before handing them to Java. The renderer drains replies even with the book closed. Only the render thread writes the book model and publishes snapshots through an atomic reference. A missing handshake leaves gameplay actions disabled. The preview warning appears in MP. Local chat notifications return to the main thread through the intent queue.

## Data discovery [OFFLINE-VERIFIED]

`PackLoader` reads `media/data/theme.json`, `media/data/packs/*/pack.json` and the `media/data/knoxquest_packs/` roots of active mods. `KnoxQuestData` reads indexes and checks client folder hints against server files and active mods. Publish an `index.json` for reliable discovery before login. Pack priority, required mods, ID scope, language fallback and examples are in [PACK_FORMAT](PACK_FORMAT.md). Ctrl+R reloads client data transactionally. A failed reload keeps the last book. Restart for server definitions and font changes. The JAR carries no JSON, fonts or textures.

## Progress and payment [OFFLINE-VERIFIED]

`OnClientCommand` supplies the actor. The server resolves the username and group, expires elapsed cycles and checks direct prerequisites, sibling limits and task order before credit. The tracker index groups eligible tasks by event and expires when the group version or registry changes. Timed actions check outcomes. Travel uses a bounded sample every two seconds. Inventory checks run on request. The client cannot set progress, select a payout amount or supply a deadline.

`KnoxQuest_State` holds personal records, team progress and claim ledgers. A proposed join checks the union of completions and the maximum per task before moving any claims. A shared stage updates the group's stage set. The server plans the batch, reserves each key before delivery and publishes shared progress separately from personal rewards. Uncertain grants stay reserved. See [ADR-010 and ADR-012](DECISIONS.md) for timer, split and branch rules.

## Rendering and input [OFFLINE-VERIFIED]

Four thin advice classes target `Display.update(Z)V`, `Mouse.update()V`, `KeyboardState.isKeyDown(I)Z` and `UIManager.isModalVisible()Z`. The no-argument display overload stays untouched. The renderer saves and restores the current ImGui context and draw FBO, owns its GL3 backend and chains GLFW input callbacks. It skips vanilla debug ImGui. The HUD uses the foreground draw list without an interactive window. A queued press retains its coordinates through the next frame; chapter selection runs before graph drawing. Item textures are resolved on demand and retain atlas UVs. See [the design system](DESIGN_SYSTEM.md) and [ADR-005](DECISIONS.md).

## Editor and publication [OFFLINE-VERIFIED]

The main menu opens a local editing session while the client flag is clear and no player exists. World entry drops that session. In SP and MP the Lua handshake controls editor access. `PackDialog` handles explicit file and clipboard actions. `PackTransfer` checks ZIP entries, byte counts and CRCs, then passes decoded objects through `PackSchema` and the same graph loader used by the editor. A paste validates the combined draft before adding one history entry.

`PackWriter` stages a user tree under `<cache>/Lua/KnoxQuest/packs/`, moves the old tree to a backup on replacement, moves the new one into place and atomically replaces `index.json` under a writer lock. Each rename is atomic. A crash between renames can require restoring the backup. Java and Kahlua read the same index with the [storage caveat](API_CONTRACT_ZB_B4223.md#13-user-files-on-b42230-offline-verified). The server can load a published user pack from its editor store after a restart. Clients never install a received publication on disk.

In SP the writer holds the installation lock and keeps the original tree and index until `editor_reloaded`. Rejection or an unacknowledged disconnect restores the prior files. If a move fails, the writer keeps the lock and retries only unfinished moves on disconnect.

In MP a server snapshot lists active, unpublished disk packs as `p:<id>=1`. The client applies this list together with the complete set of publications for that revision. Local admin imports go to `<cache>/KnoxQuest/drafts/`, outside the gameplay index. Leaving the session discards the server catalog before local discovery, even if a local pack is malformed. A stored publication with inactive dependencies stays in ModData and drops out of the active set. An admin must restore the dependencies before publishing it again.

`AtlasEditor` uses `EditSession` to track the active draft, clipboard, history and the state submitted by each save. `EditorInspector` edits a detached copy. Java validates the full book before applying an edit. SP stages JSON and backups beside their destinations. The writer retains the replacement list until the Lua registry accepts the reload. An explicit rejection restores the files.

`ServerEditor` resolves the author from the connection, checks privileges, reassembles chunks, validates the schema and builds a temporary catalog. Only a matching author, pack owner, draft token and base revision can publish. See [ADR-013](DECISIONS.md) for storage and privacy limits. The client waits for the full set of published packs at the announced revision. Queued actions carry the revision the player saw. The server checks it before applying the action.

Each progress snapshot has a sequence number and numbered fragments. Only the complete newest snapshot updates the profile and permissions. If a publication or progress snapshot remains incomplete after the initial handshake, the bridge requests a new sync up to three times at 30-second intervals. For a disk pack at the installed revision, repair the local files and press Ctrl+R to retry the announced IDs. A Java read failure after Lua accepted an SP save leaves the new files intact.

## Live acceptance [UNVERIFIED]

Check dedicated networking, save/restart, draft publication, interrupted grants, SP pause restoration, chat availability, cursor recapture and Viewpoint/FrameGen order in game. Inventory and ModData saves have no common transaction.
