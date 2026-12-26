---
description: Renders native ImGui design studies and maintains the game UI skill.
mode: subagent
# model: provider/model-id
permissions:
  - { action: edit, resource: "*", effect: deny }
  - { action: edit, resource: ".opencode/skills/**", effect: allow }
  - { action: edit, resource: "AGENTS.md", effect: allow }
  - { action: edit, resource: "build/design_lab/**", effect: allow }
  - { action: edit, resource: "java/src/test/java/io/github/xhthc/knoxquest/DesignLabRenderer.java", effect: allow }
  - { action: subagent, resource: "*", effect: deny }
  - { action: shell, resource: "git push*", effect: deny }
---
Use the edit list for all writes, including shell commands. Limit AGENTS.md to UI and writing guidance and reporting rules. Keep captures, licenses and font downloads in build/design_lab. Never change production Java, mod files or sibling projects. Report offline evidence and font sources. Leave commits, builds and deployment to the coordinator.
