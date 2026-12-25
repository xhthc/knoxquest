# Security Policy

## Scope

QuestBook includes a client-side Java bytecode mod (`media/java/client/QuestBook_Client.jar`) loaded by ZombieBuddy and server-side Lua scripts handling multiplayer progression and rewards.

Security-sensitive issues include:
- Reward duplication, inventory spoofing, or privilege escalation in multiplayer (`OnClientCommand` validation).
- Path traversal or unsafe file access when loading external quest packs or saving Edit Mode drafts.
- Unauthorized network calls, arbitrary code execution, or unsafe reflection in client Java code.

## Reporting a Vulnerability

Please do **not** open a public issue for exploitable multiplayer or security vulnerabilities.
Use GitHub's **Private Vulnerability Reporting** (Security Advisories) on the repository, or contact the maintainers directly with:
- Affected version / commit SHA
- Reproduction steps
- Minimal proof-of-concept and suggested mitigation

We aim to acknowledge reports within 72 hours.
