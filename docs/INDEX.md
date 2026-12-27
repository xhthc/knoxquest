# KnoxQuest Documentation Index

Start every session by reading **this file**, [`STATUS.md`](STATUS.md), and [`DECISIONS.md`](DECISIONS.md).

| Document | Purpose | Audience |
| --- | --- | --- |
| [`STATUS.md`](STATUS.md) | Current phase (0..5), gate checklists, open decisions, client JAR SHA-256 log | All agents, owner |
| [`DECISIONS.md`](DECISIONS.md) | Numbered Architecture Decision Records (ADR-001..ADR-005+) | All agents, reviewer |
| [`SPEC.md`](SPEC.md) | Locked MVP-to-v1 scope, task/reward types, MP protocol, explicit Non-Goals | All agents |
| [`ARCHITECTURE.md`](ARCHITECTURE.md) | Hybrid Java/ImGui client + pure Lua server, external JSON pack API, hot-reload | Neon, reviewer |
| [`API_CONTRACT_ZB_B4223.md`](API_CONTRACT_ZB_B4223.md) | Verified local audit of PZ 42.23.0, ZombieBuddy 2.3.4, Viewpoint 0.1.7.2, DCN, ArcFrame | Neon, Astra, reviewer |
| [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md) | Visual tokens, dark slate palette, Cyrillic typography, node shapes/states, motion | Astra, Neon |
| [`MOTION_SPEC.md`](MOTION_SPEC.md) | Springs, graph effects, glyphs and reduced motion | Client developers |
| [`PACK_FORMAT.md`](PACK_FORMAT.md) | External packs, vanilla survival guide, editor workflow and publication | Pack authors, Neon |
| [`HANDOFF_TEMPLATE.md`](HANDOFF_TEMPLATE.md) | Compact `<= 2 KB` review handoff template for external reviewer chat | Owner, all agents |
| [`CODEBASE_MAP.md`](CODEBASE_MAP.md) | Auto-generated concise file tree (`python scripts/validate_all.py --update-map`) | All agents |

## Key Schemas & Scripts

- JSON Schemas: [`schemas/`](../schemas/) (`theme`, `pack`, `chapter_group`, `chapter`, `reward_table`, `emergency_items`)
- Validation Gate: [`scripts/validate_all.py`](../scripts/validate_all.py)
- Companion mod: [Starter pack](../templates/starter_pack_mod/README.md), [`scripts/new_pack.py`](../scripts/new_pack.py)
- Client and server archives: [`scripts/package_release.ps1`](../scripts/package_release.ps1)
- Review Packet Generator: [`scripts/make_review_packet.py`](../scripts/make_review_packet.py)
- Project Constitution: [`AGENTS.md`](../AGENTS.md)
