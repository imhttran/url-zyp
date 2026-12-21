# Scenario B — Brownfield enhancement

This is a brownfield change to the existing URL shortener implementation from
Scenario A. Analyze the existing codebase, APIs, persistence, tests, and risks
before designing the change. Preserve existing behavior and backward
compatibility.

1. Fix the defect recorded by the Scenario A correctness review: `LinkController`
   builds the redirect `Location` header with `URI.toASCIIString()`, which
   applies Unicode NFC normalization. As a result, a stored URL containing
   decomposed characters redirects to a different byte sequence than the stored
   URL, and some valid 2048-character URLs (for example repeated U+0958) expand
   past the 32KB response header limit after the click has already been
   persisted. Encode the stored URL's raw UTF-8 bytes for `Location` without NFC
   normalization (or otherwise ensure the redirect matches the stored URL bytes
   and stays within the configured header limit), and add regression tests using
   a decomposed character and a header-expanding character.
2. Add optional user-defined aliases to `POST /api/links`. The request body may
   include an optional `alias`:
    - aliases must match `^[A-Za-z0-9_-]{3,32}$`; invalid aliases return `400`;
    - aliases must be unique; an alias already in use by a link returns `409`;
    - generated codes must not collide with existing aliases or codes;
    - `GET /{code}` and `GET /api/links/{code}/stats` work for aliases the same
      way as generated codes;
    - requests without `alias` keep their existing behavior unchanged.
3. Update tests (JUnit 5) to cover aliases, invalid and duplicate aliases,
   persistence across restart, concurrent alias/code creation, the defect
   regression, and existing behavior.
4. Update API documentation in `shortener/openapi.yaml` and usage
   documentation in `README.md` or `shortener/README.md`.

Plan the work through the full lifecycle: implementation, testing,
documentation, at least one independent read-only review task, and a final
release task. Do not modify `docs/PRD.md`, `docs/PLAN.md`, `docs/DECISIONS.md`,
`docs/ASSESSMENT.md`, `AGENTS.md`, `CLAUDE.md`, build files, `Makefile`, or
orchestrator code. Do not edit files outside your declared write scope.
