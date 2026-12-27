# The Corner House

1. Copy `starter_pack_mod` to a new folder named `MyQuestPack`. To start with unique IDs, run `python scripts/new_pack.py --out build/RiverWatch --mod-id RiverWatch --pack-id river_watch --title "River Watch"` from the KnoxQuest repository instead.
2. Put that folder in `Zomboid/mods/`. Check for `42/mod.info` directly inside it. Enable KnoxQuest and the companion mod. Restart the game.
3. Press **F9** in the main menu. Open **Kitchen supplies**, click the pencil and right-click a quest. Edit its properties, click **Apply** and press **Ctrl+S**.

Follow the eight nails from the two kitchen rewards to the tool choice. The second chapter links back to that choice. Edit the JSON under `42/media/data/knoxquest_packs/`. Keep the index, directory and manifest ID in sync. For a pack that hides the guide, add `"replacesPacks": ["vanilla_b42"]` to `pack.json` or pass `--replace-vanilla`. Existing progress stays in the save.

Keep backups outside your release. On a server, enable the same companion on both sides. Test hand-ins and rewards in a disposable world.
