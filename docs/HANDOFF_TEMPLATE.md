# External Reviewer Handoff Template (<= 2 KB)

Use `python scripts/make_review_packet.py` to generate a scrubbed packet in `build/review_packet.md`, or fill this compact template when pasting updates into an external review chat.

---

## KnoxQuest Review Handoff

- **Phase / Milestone:** `<Phase X — short title>`
- **Agent / Role:** `<Neon Architect | Astra Coder | Reviewer>`
- **Branch / Commit:** `<branch @ short-sha>`
- **Client JAR SHA-256 changed?** `<No | Yes: <sha256>>`

### Scope & Changes
- `<bullet 1: file/module + why>`
- `<bullet 2: file/module + why>`

### Verification Results
- `python scripts/validate_all.py`: `<PASS / FAIL>`
- Offline ZB weave test: `<PASS / N/A>`
- Live PZ 42.23.0 test (Arc B580 / GTX 1060 / MP): `<PASS / UNVERIFIED>`

### Key Risks / Review Questions
1. `<Specific MP anti-dupe, Viewpoint/ImGui, Kahlua, or ADR question>`
2. `<Open decision needed from reviewer/owner>`

### Scrubbing Check
- [ ] Confirmed zero secrets, tokens, private IPs, usernames, or local user paths in pasted diff.
