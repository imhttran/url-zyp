# Zyp — URL Shortener

Zyp is a URL shortener service: Java 21, Spring Boot 3.5, one JSON store file, port
8082. New work runs through governed [Detent](https://github.com/imhttran/Detent)
workflows. The project began as an agentic software-engineering assessment; see
[Assessment history](#assessment-history).

Run every command in this README from the repository root.

## Prerequisites

- Java 21 (Gradle enforces the toolchain; `.java-version` pins jenv locally)
- GNU Make and Git
- The Gradle Wrapper (`./gradlew`); no system Gradle is required

## Setup and build

From a fresh clone:

```sh
make setup     # configure the repository-local Git hooks
make verify    # run every quality gate
```

`make setup` does not download dependencies or modify global configuration. The
`pre-push` hook runs `make verify`.

| Target               | Purpose                                                           |
| -------------------- | ----------------------------------------------------------------- |
| `make help`          | List targets                                                      |
| `make setup`         | Configure a fresh clone (runs `install-hooks`)                    |
| `make install-hooks` | Configure repository-local Git hooks                              |
| `make build`         | Build the shortener, including tests and quality checks           |
| `make run`           | Run the shortener on port 8082                                    |
| `make test`          | Run the JUnit 5 tests only                                        |
| `make format`        | Apply Spotless formatting                                         |
| `make lint`          | Check Spotless formatting and SpotBugs                            |
| `make coverage`      | Generate the JaCoCo report                                        |
| `make verify`        | Clean build with tests, Spotless, SpotBugs, and JaCoCo            |
| `make clean`         | Remove build output (runtime data under `var/` is preserved)      |

`make verify` must pass before delivery. CI runs the same target.

## Running the shortener

```sh
make run                         # or: ./gradlew :shortener:bootRun
```

The API contract is [shortener/openapi.yaml](shortener/openapi.yaml); usage details are
in [shortener/README.md](shortener/README.md). The store path is configurable via
application properties and defaults under gitignored `var/`.

`shortener.link-ttl` sets the service-wide lifetime of new links:

```sh
./gradlew :shortener:bootRun --args='--shortener.link-ttl=7d'
```

- Default `30d`. Accepts Spring Boot durations (`1m`, `12h`, `30d`, or ISO-8601
  such as `PT12H`; a bare number means milliseconds), from `1m` to `365d`
  inclusive. Any other value makes startup fail.
- The lifetime is fixed at creation and not sliding. Changing the property does
  not alter existing links. There is no per-link override or unlimited mode.
- Links stored without `expiresAt` never expire. Expired links return `410`, keep
  their statistics and reserved code or alias permanently, and are never cleaned
  up. Details are in `shortener/README.md`.

## Running workflows with Detent

New work can run through standalone [Detent](https://github.com/imhttran/Detent), which
reads [detent.json](detent.json). Install and configure Detent from its own README, then
run it from this repository's root:

```sh
detent preflight
detent run --issue imhttran/url-zyp#<number> --approval-policy standard
```

`detent.json` calls the Makefile targets above. Its choices that are not obvious:

- **Gradle home:** Java ignores the `HOME` that Detent sets, so Gradle would use
  `~/.gradle`, which the sandbox denies. Each command passes
  `--gradle-user-home "$(HOME)/.gradle"`, expanded by Make to Detent's per-workflow
  cache. That cache is outside the workspace that agents can edit.
- **Warm-up:** `warm` runs `make build` once, unsandboxed and with network access, to
  download Gradle and its dependencies. All later commands run offline.
- **Verification:** `verify` and `verify_all` are the same command, because Detent
  requires both fields and the repository has one module.
- **Write scopes:** workflows may change the shortener's sources, tests, and API docs,
  plus `README.md` and the PRD, plan, and decisions. Build files, scenarios, and
  submission evidence are protected, so a change that needs a new dependency requires a
  separate maintainer pull request first.

This configuration has been verified on macOS only.

## Known limitations

- The JSON store is forward-only after expiration fields are written (older builds that
  reject unknown fields fail to start on upgraded files).
- Expired links and their historical analytics are retained permanently, so the store
  grows and expired codes/aliases remain reserved. Expiry uses the wall clock.
- There is no authentication, rate limiting, or request-body size limit, and aliases are
  anonymous first-come-first-served names.

## Documentation

- [docs/PRD.md](docs/PRD.md): requirements and architecture. §3.5 is the current
  shortener scope; the orchestrator sections are historical.
- [docs/PLAN.md](docs/PLAN.md): the completed assessment plan and traceability.
- [docs/DECISIONS.md](docs/DECISIONS.md): architectural and policy decisions.
- [docs/GIT-WORKFLOW.md](docs/GIT-WORKFLOW.md): branches, worktrees, and pull requests.
- [AGENTS.md](AGENTS.md): authoritative instructions for coding agents (`CLAUDE.md`
  imports it).

## Assessment history

The assessment submission also contained an embedded Go orchestrator, Detent's
predecessor, which built the shortener through three real-provider scenarios. It was
retired from `main` in
[issue #36](https://github.com/imhttran/url-zyp/issues/36)
([D14](docs/DECISIONS.md#d14-retire-the-embedded-orchestrator)). The tag
[`submission-v1`](https://github.com/imhttran/url-zyp/tree/submission-v1) (commit
`b5bab7f`) preserves the complete submission, including the
[orchestrator source](https://github.com/imhttran/url-zyp/tree/submission-v1/orchestrator)
and the lifecycle skills. To reproduce the assessment, check out the tag and follow its
README:

```sh
git checkout submission-v1
```

The assessment evidence stays on `main` unchanged, so commands and paths in it refer to
the tag:

- [docs/ASSESSMENT.md](docs/ASSESSMENT.md): the final assessment report.
- [docs/GRADER-NOTE.md](docs/GRADER-NOTE.md): note for graders.
- [docs/evidence/plans.md](docs/evidence/plans.md) and
  [docs/evidence/execution-records.json](docs/evidence/execution-records.json):
  sanitized workflow plans and execution records.
- [scenarios/](scenarios/): the three scenario requests.
