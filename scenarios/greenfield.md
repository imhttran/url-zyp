# Scenario A — Greenfield URL shortener

Starting point: the minimal Java 21 / Spring Boot foundation in `shortener/`.

Build the URL shortener core in the Spring Boot module (`:shortener`, port 8082)
using only existing dependencies (no new dependencies; validation is manual;
single process; no authentication or rate limiting):

- `POST /api/links` with JSON `{"url": "..."}` returns `201` with
  `{"code": "...", "shortUrl": "...", "url": "..."}`. Return `400` unless the URL
  uses `http` or `https`, has a host, and is at most 2048 characters; malformed
  JSON is `400`.
- `GET /{code}` returns `302` to the stored URL and records a click; unknown
  codes return `404`.
- `GET /api/links/{code}/stats` returns `200` with
  `{"code": "...", "url": "...", "createdAt": "...", "clicks": 0, "lastAccessedAt": ...}`
  and `404` for unknown codes.
- Persistence: store links in one JSON file using Jackson with atomic
  temp-file-and-move writes so state survives application restart. The storage
  path must be configurable via an application property and default under the
  gitignored `var/` directory (for example `var/shortener/links.json`). A corrupt
  store must fail startup instead of being overwritten. A failed store write
  returns `500` and must never silently lose a link or a click.
- Reliability: concurrent requests must not lose clicks or create duplicate
  codes; generated code collisions are retried; generated codes are short and
  URL-safe.
- Tests: JUnit 5 tests covering success paths, validation and error paths,
  redirect and click accounting, stats, persistence across application restart
  with temporary directories, concurrent access/collision behavior, corrupt
  store startup failure, and failed store writes.
- API documentation: define the API in `shortener/openapi.yaml` and document
  build/run/API usage in `README.md` or `shortener/README.md`.

Plan the work through the full lifecycle: implementation, testing,
documentation, two independent read-only review tasks (correctness and security)
that can run in parallel and are joined by the release task, and a final release
task. Do not modify `docs/PRD.md`, `docs/PLAN.md`, `docs/DECISIONS.md`,
`docs/ASSESSMENT.md`, `AGENTS.md`, `CLAUDE.md`, build files, `Makefile`, or
orchestrator code. Do not edit files outside your declared write scope.
