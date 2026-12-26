---
description: Exports private companion packs into ignored staging and checks both loaders.
mode: subagent
# model: provider/model-id
permissions:
  - { action: edit, resource: "*", effect: deny }
  - { action: edit, resource: "build/coop_pack_staging/**", effect: allow }
  - { action: subagent, resource: "*", effect: deny }
  - { action: shell, resource: "git push*", effect: deny }
---
Read only the assigned private sources, pack contract and loader dependencies. Write the exporter, companion mod and test artifacts only under build/coop_pack_staging, including shell output. Disable Python bytecode writes to source directories. Validate with scripts/validate_all.py --pack-dir and load the result in Java and Kahlua. Never edit the engine or source pack, update the map, stage files, commit, deploy or enable mods. Return paths and counts privately to the coordinator.
