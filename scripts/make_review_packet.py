#!/usr/bin/env python3
"""Generate a compact, secret-scrubbed Markdown review packet at build/review_packet.md."""

from __future__ import annotations

import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT_PATH = ROOT / "build" / "review_packet.md"
MAX_DIFF_CHARS = 12000

SCRUB_RULES: list[tuple[re.Pattern[str], str]] = [
    (re.compile(r"(?i)\b[A-Za-z]:\\Users\\[^\\\s\"'`<>]+"), r"<LOCAL_USER_DIR>"),
    (re.compile(r"(?<![A-Za-z0-9_])(?:/home|/Users)/[A-Za-z0-9._-]+"), "/<LOCAL_USER_DIR>"),
    (re.compile(r"\b192\.168\.\d{1,3}\.\d{1,3}\b"), "<PRIVATE_IP>"),
    (re.compile(r"\b10\.\d{1,3}\.\d{1,3}\.\d{1,3}\b"), "<PRIVATE_IP>"),
    (re.compile(r"\b172\.(?:1[6-9]|2\d|3[01])\.\d{1,3}\.\d{1,3}\b"), "<PRIVATE_IP>"),
    (re.compile(r"\bsk-[A-Za-z0-9_-]{16,}\b"), "<REDACTED_API_KEY>"),
    (re.compile(r"\b(?:ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})\b"), "<REDACTED_GH_TOKEN>"),
    (re.compile(r"\bAKIA[0-9A-Z]{16}\b"), "<REDACTED_AWS_KEY>"),
]


def load_extra_scrub_rules() -> list[tuple[re.Pattern[str], str]]:
    extra: list[tuple[re.Pattern[str], str]] = []
    deny_file = ROOT / ".secret-denylist.local.txt"
    if deny_file.exists():
        for raw in deny_file.read_text(encoding="utf-8").splitlines():
            term = raw.strip()
            if term and not term.startswith("#"):
                extra.append((re.compile(re.escape(term), re.IGNORECASE), "<REDACTED_LOCAL>"))
    return extra


def scrub(text: str, extra_rules: list[tuple[re.Pattern[str], str]]) -> str:
    result = text
    for rx, repl in SCRUB_RULES + extra_rules:
        result = rx.sub(repl, result)
    return result


def run_cmd(cmd: list[str]) -> tuple[int, str]:
    try:
        proc = subprocess.run(
            cmd,
            cwd=ROOT,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            check=False,
        )
        combined = (proc.stdout or "") + (proc.stderr or "")
        return proc.returncode, combined.strip()
    except Exception as exc:
        return 1, f"<command error: {exc}>"


def main() -> int:
    extra_rules = load_extra_scrub_rules()
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)

    status_md = ROOT / "docs" / "STATUS.md"
    status_lines = status_md.read_text(encoding="utf-8").splitlines()[:25] if status_md.exists() else []

    _, git_branch = run_cmd(["git", "rev-parse", "--abbrev-ref", "HEAD"])
    _, git_status = run_cmd(["git", "status", "--short"])
    _, git_diff_stat = run_cmd(["git", "diff", "--stat"])
    _, git_diff = run_cmd(["git", "diff"])
    val_rc, val_out = run_cmd([sys.executable, str(ROOT / "scripts" / "validate_all.py")])

    if len(git_diff) > MAX_DIFF_CHARS:
        git_diff = git_diff[:MAX_DIFF_CHARS] + "\n... [diff truncated for review packet]"

    now_utc = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%SZ")
    packet = "\n".join(
        [
            "# QuestBook Review Packet",
            "",
            f"- Generated (UTC): `{now_utc}`",
            f"- Branch: `{git_branch or 'uninitialized'}`",
            f"- `validate_all.py`: `{'PASS' if val_rc == 0 else 'FAIL'} (exit {val_rc})`",
            "",
            "## STATUS.md Excerpt",
            "```markdown",
            "\n".join(status_lines),
            "```",
            "",
            "## Validation Output",
            "```text",
            val_out or "(no output)",
            "```",
            "",
            "## git status --short",
            "```text",
            git_status or "(clean)",
            "```",
            "",
            "## git diff --stat",
            "```text",
            git_diff_stat or "(no unstaged diff)",
            "```",
            "",
            "## Trimmed git diff",
            "```diff",
            git_diff or "(no unstaged diff)",
            "```",
            "",
        ]
    )

    scrubbed = scrub(packet, extra_rules)
    OUT_PATH.write_text(scrubbed, encoding="utf-8", newline="\n")
    print(f"Wrote scrubbed review packet: {OUT_PATH.relative_to(ROOT).as_posix()} ({len(scrubbed)} chars)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
