# Quick review lens — e01-s02-frame-contract

Standalone prompt for a fresh session (different LLM if possible). The independent
quick lens could not run in the build session because subagents were unavailable at
that delegation depth; this file preserves it for review before the orchestrator
commits.

---

Read `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s02-frame-contract-plan.md` — the plan holding the acceptance criteria and intent — and the files its frontmatter `context:` lists. Read `AGENTS.md` at the repository root. Then read the unified diff of the change under review:

```powershell
cd C:\DIY\cycling-companion
git add -N .
git diff --binary
git reset --quiet
```

The change is: new `protocol/SCHEMA-v1.md`; new `protocol/src/main/kotlin/com/velocompanion/protocol/**`; new `protocol/src/test/kotlin/com/velocompanion/protocol/**`; new `gradle/verification-metadata.xml`; new plan file. Nothing tracked was modified.

Trace each acceptance criterion in the plan's frozen block and each row of its I/O & Edge-Case Matrix against the code and the tests. Pay particular attention to:

- `FrameCodec.decode` never throwing on any byte array, and the order of the version, type, oversize, fixed-length and fragment checks.
- The four-byte header layout and little-endian multi-byte fields against `SCHEMA-v1.md`.
- `BulkFragmenter` chunk size `attPayload − 6`, the 16-fragment ceiling, `messageId`/`fragmentIndex` identity, and `BulkReassembler` assembly key, 400 ms timeout and no-partial-payload rule.
- `Utf8.truncate` cutting at code-point boundaries for Cyrillic and emoji.
- `Hkdf` (RFC 5869), `PinKdf` (PBKDF2-HMAC-SHA256, 210 000 iterations) and `KeyConfirmation.pairProofTag` transcript order and tag truncation.
- `:protocol` purity: no `android.*`/`androidx.*`, I/O, clock, logger, randomness without injection, serialization, reflection or coroutines in `protocol/src/main`.
- Golden vectors being fixed literals, not values recomputed from the code under test.

Report unmet requirements, invariant violations, broken rules, and bugs. Each finding: location, what goes wrong, evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority or ranking. Review by inspection only: do not modify code, run builds/tests, invoke skills or spawn subagents.
