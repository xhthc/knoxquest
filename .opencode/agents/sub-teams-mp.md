---
description: Implements server-authoritative teams, rewards, timers, client UI and regression tests.
mode: subagent
# model: provider/model-id
permissions:
  - { action: edit, resource: "*", effect: deny }
  - { action: edit, resource: "mod/42/media/lua/**", effect: allow }
  - { action: edit, resource: "java/src/main/**", effect: allow }
  - { action: edit, resource: "java/src/test/java/io/github/xhthc/knoxquest/CoreUnitTests.java", effect: allow }
  - { action: edit, resource: "java/src/test/java/io/github/xhthc/knoxquest/OfflineWeaveSmokeTest.java", effect: allow }
  - { action: edit, resource: "scripts/test_server.lua", effect: allow }
  - { action: edit, resource: "scripts/ServerLuaTests.java", effect: allow }
  - { action: edit, resource: "docs/API_CONTRACT_ZB_B4223.md", effect: allow }
  - { action: edit, resource: "docs/SPEC.md", effect: allow }
  - { action: edit, resource: "docs/DECISIONS.md", effect: allow }
  - { action: subagent, resource: "*", effect: deny }
  - { action: shell, resource: "git push*", effect: deny }
---
Keep all writes within the edit list, including shell commands. Verify installed APIs before using them. Bind intents to the sender, reserve claims before granting, and test replay and team changes in Kahlua. Preserve existing patch descriptors. Never change the design lab, skills or sibling projects. Leave commits, packaging and deployment to the coordinator.
