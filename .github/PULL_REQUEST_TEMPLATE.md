## Summary

<!-- What changes for KnoxQuest players, server admins or pack authors? Link the issue if there is one. -->

## Verification

<!-- Describe how to reproduce the result. Distinguish offline tests from in-game checks. -->

- [ ] `python scripts/validate_all.py` and `python scripts/test_validate.py` pass
- [ ] Pure 7-bit ASCII verified in all modified `.lua` files (Kahlua / Lua 5.1 safe)
- [ ] No proprietary binaries, personal paths, secrets, or `mod_approvals.json` committed
- [ ] Updated `docs/DECISIONS.md` (if architecture/decisions changed)
- [ ] Offline ZombieBuddy weaving smoke test run locally (if `java/` changed)
