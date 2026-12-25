## Summary

- What changed and why?
- Related milestone / ADR (if any):

## Verification

- [ ] `python scripts/validate_all.py` passes with 0 errors
- [ ] Pure 7-bit ASCII verified in all modified `.lua` files (Kahlua / Lua 5.1 safe)
- [ ] No proprietary binaries, personal paths, secrets, or `mod_approvals.json` committed
- [ ] Updated `docs/STATUS.md` and `docs/DECISIONS.md` (if architecture/decisions changed)
- [ ] Offline ZombieBuddy weaving smoke test run locally (if `java/` changed)
