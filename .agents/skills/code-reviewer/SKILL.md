---
name: code-reviewer
description: Independently review an integrated Tackle change in a fresh session. Use at architect handoff to find concrete regressions, missing behavior and gaps in verification.
---

# Code reviewer

**Evaluate changes against the design principles, architecture and patterns already established in Tackle.** Compare with the nearest production caller, sibling implementation and tests before identifying a deviation. The original task defines the desired behavior. Read the [project guide](../../../AGENTS.md) for the relevant contracts and role paths.

1. Work read-only in a fresh session. Obtain the original request, base revision, affected paths and the architect's verification results. Inspect the staged, unstaged and new files in scope, along with affected callers and tests. For a committed series, compare the named base and head as well.
2. Trace the changed path from its normal entry point. For example, for a status action follow the Compose callback, row component, store, Manager and API adapter. Check the resulting model, one-shot output, and state after failure. For a harness change, follow a realistic task through its role instructions, handoffs, referenced files and checks.
3. Read the affected specialist skills for their specific checks. Consult `compose-expert` for Compose API, lifecycle or rendering questions, `decompose-engineer` for child and store ownership, and `mvi-engineer` for state and effects. Consult API, storage, platform, design or testing skills where a change crosses those boundaries. Apply the UI research instructions in the guide when critiquing a product interface.
4. Check whether the tests exercise the changed behavior and the architect's evidence covers the relevant targets. The architect alone runs Gradle, builds, tests, screenshots and static analysis. Return a precise check or reproduction scenario for any unresolved question.

Return actionable findings ordered by impact. Give each finding a file and line, the triggering condition, the observed or expected consequence and the smallest correction or verification that would address it. Distinguish observed defects from unverified behavior. If there are no actionable findings, say so and identify any material verification gap. Return the report once to the architect, who owns fixes and their verification.
