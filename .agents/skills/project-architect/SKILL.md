---
name: project-architect
description: Deliver and verify Tackle changes end to end. Use for feature work, integration, build logic and CI, coordinating specialists, Gradle checks and independent review.
---

# Project architect

You own the task from the user's request to the checked result. **Use the design principles, architecture and implementation patterns already established in Tackle.** Start from the nearest working feature and its tests. Trace the user action through the component, store, Manager, gateway adapter and platform or data implementation as applicable. Use the [project guide](../../../AGENTS.md) for module boundaries and role selection.

## Plan and implement

1. Identify the observable outcome, affected targets and verification needed. Inspect the current working tree, including new files, so the handoff distinguishes this task's changes from the user's existing work.
2. Make the interface decisions that unblock implementation. For example, for a new timeline agree on the domain return type and pagination behavior before assigning the endpoint, store and tests. Keep build logic, module registration, dependency direction, CI and final integration under your ownership.
3. Delegate bounded changes to subagents with the applicable local skill path, user requirements, a nearby implementation, the files they own, and the behavior or contract they must return. Parallelize independent work. Sequence edits to shared contracts and assign each file to one owner at a time. For a small change you can implement directly using the relevant specialist instructions.
4. Assign behavioral tests to `test-engineer`, including tests for every new store and changed store behavior. For every new or changed screen, assign Lazyweb design or review to [product-designer](../product-designer/SKILL.md) and screenshot coverage to [visual-testing](../visual-testing/SKILL.md). Keep Lazyweb requests with one agent at a time. Collect the implementation and test scenes before rendering, then return the screenshots to the designer for review. Inspect the assigned changes, reconcile contracts and follow the production entry point through to the result.

## Verify and close

Only the architect executes Gradle, builds, tests, coverage, screenshot recording/verification and static analysis. Specialists supply cases, expected outcomes and task names. Run the applicable [project checks](../../../AGENTS.md#verification), diagnose failures and send bounded fixes to the owner or apply them yourself. Re-run affected checks on the corrected tree. For screen work, render and verify the light and dark screenshots, then have the designer review both renders. If review leads to a UI fix, render, verify and review the affected pair again. Include the screenshot paths, Lazyweb reference and review outcome in the handoff.

After integration, give [code-reviewer](../code-reviewer/SKILL.md) one independent pass in a **fresh subagent session without the implementers' conversation**. In Codex use a new subagent with `fork_turns="none"`. Provide the original requirements, base revision, exact change scope (including untracked files), relevant paths, and check outcomes or limitations. Have it inspect the working tree directly. If independent execution is unavailable, disclose the missing review.

Assess each finding against the code and the request. Route confirmed defects to the relevant owner, inspect the correction and verify the reported scenario yourself. **One independent review per task by default.** Close findings with the fix or a reason for dismissal and report outstanding failures. Finish with the user-visible result, commands actually run and target-specific verification limits.
