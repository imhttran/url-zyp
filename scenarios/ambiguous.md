# Scenario C — Ambiguous requirement

This is a change to the existing URL shortener implementation. Shortened links
should expire automatically after some time. Make expiration configurable and
handle expired links appropriately.

Preserve existing behavior for non-expired links and existing persisted data.
Use the existing Spring Boot module and dependencies (no new dependencies); do
not modify `docs/PRD.md`, `docs/PLAN.md`, `docs/DECISIONS.md`,
`docs/ASSESSMENT.md`, `AGENTS.md`, `CLAUDE.md`, build files, `Makefile`, or
orchestrator code. Document the API and configuration changes in
`shortener/openapi.yaml` and usage documentation, and add JUnit 5 tests covering
the clarified behavior, boundaries, persistence across restart, and regressions.

Plan the work through the full lifecycle: implementation, testing,
documentation, at least one independent read-only review task, and a final
release task. Do not edit files outside your declared write scope.
