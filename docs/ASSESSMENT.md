# Assessment Report

## Executive Summary

This assessment delivers a lightweight agentic software-engineering orchestrator
in Go (standard library only) and a Java 21 / Spring Boot URL shortener built and
improved through three real-provider orchestrated scenarios. The orchestrator owns
the workflow state machine, dependency graph, bounded parallel scheduling, human
approvals and clarifications, policy and verification gates, persistent local
state/events, bounded retries, eligible provider fallback, Git checkpoints and
rollback, safe stop/resume, bounded replanning, and event-derived metrics. Claude
Code performs the engineering work through one-shot `-p` invocations; no custom
LLM conversation loop or coding-agent harness is implemented.

The three applied scenario outcomes are:

- **Scenario A (greenfield)** — workflow `20261221-042225-638d16a7` completed and
  was applied; it produced the shortener API, persistence, tests, and docs from the
  minimal Spring Boot foundation.
- **Scenario B (brownfield)** — workflow `20261221-051336-75c09348` completed and
  was applied; it fixed the greenfield redirect-encoding defect, added validated
  optional aliases, updated tests/docs, and demonstrated controlled verification
  failure retry/rollback, primary-exhaustion fallback, human plan rejection, and
  review-driven replanning.
- **Scenario C (ambiguous)** — workflow `20261221-064026-10d2f722` completed and
  was applied; it first blocked on five operator clarification questions, then
  implemented configurable fixed expiration (`shortener.link-ttl`, default 30d,
  inclusive `1m`–`365d`), `410 Gone` for expired GET/HEAD, `200` historical stats,
  legacy non-expiring records, permanent retention/reservation, and nullable
  `expiresAt` responses.

Final verification after the independent EGM implementation review and fixes:
`make verify` exited 0 (Go format/vet/race/coverage/build; Java 149 tests with 0
failures/errors/skips, Spotless, SpotBugs 0 bugs, JaCoCo), provider preflight
passed for both profiles, real-provider read-only smoke tests passed for both
profiles, and the opt-in macOS sandbox integration test passed. All earlier
failed, stopped, and superseded workflow records were preserved unmodified and
are documented below; no intermediate Git commits were created.

## Requirements Coverage

| Assessment requirement                          | Implementation and observed evidence                                                                                                                                                                                                                                                             |
| ----------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| A1 Requirement understanding and ambiguity      | Requirements tasks produce normalized artifacts and blocking `open_questions`; Scenario C workflow `20261221-064026-10d2f722` recorded five operator clarification answers at `2026-12-21T07:14:17Z` before design/implementation proceeded.                                                     |
| A2 Task decomposition and dependency validation | Planning produces validated DAG tasks with skills, write scopes, retry budgets, and high-impact flags; Scenarios A/B/C ran validated plan revisions, including Scenario B's review-driven revision 2 approval.                                                                                   |
| A3 Brownfield codebase reasoning                | Scenario B workflow `20261221-051336-75c09348` ran impact analysis in parallel with requirements and used the existing codebase/artifacts; Scenario C also ran brownfield impact analysis.                                                                                                       |
| A4 Workflow orchestration                       | Engine, JSON state/events, dependency scheduling, bounded parallel reads/review batches, joins, approvals/clarifications, retries/fallback/rollback, stop/resume, replans, policy gates, audit events, and metrics are implemented and exercised by the three scenarios and deterministic tests. |
| A5 Engineering output generation                | Shortener production code, JUnit 5 tests (149 total), `shortener/openapi.yaml`, `shortener/README.md`, and root README updates were produced in isolated workspaces, verified, approved, and applied.                                                                                            |
| A6 Validation and risk control                  | Diff/write-scope/protected-path/secret/read-only/source-fingerprint checks; sandboxed formatting and `make verify-module`/`make verify`; independent review tasks; EGM implementation review and targeted fixes are recorded.                                                                    |
| A7 Controlled autonomy                          | Human design/plan/release approvals and high-impact task approvals were recorded with subject hashes and tokens; clarifications were operator-provided; agents could not approve their own work.                                                                                                 |
| A8 Final engineering summary                    | This report records actual workflow evidence, approvals, failure analysis, metrics, verification, EGM disposition, security boundaries, and limitations.                                                                                                                                         |

## Architecture Overview

- **Orchestrator (`orchestrator/`)**: one Go standard-library CLI
  (`preflight`, `run`, `resume`, `approve`, `reject`, `apply`, `status`,
  `metrics`) backed by `internal/provider`, `internal/state`,
  `internal/workspace`, `internal/skill`, and `internal/workflow`. Workflow state
  is atomic JSON under gitignored `var/workflows/<id>/state.json`; audit events
  are append-only JSONL; artifacts are hashed; provider outputs are redacted.
  Workspaces are isolated copies under `var/workspaces/<id>` with the Git
  directory outside the copy. Engine-owned verification runs under the macOS
  sandbox profile; approved output is applied only after a release approval bound
  to the cumulative diff hash and plan revision.
- **Shortener (`shortener/`)**: Java 21 / Spring Boot `link` package with manual
  URL/alias validation, atomic single-file JSON persistence, click analytics,
  custom aliases, fixed creation-time expiration (`expiresAt`), strict
  legacy-compatible loading, `410 Gone` expired redirects, `200` historical
  stats, and retained/reserved expired records. OpenAPI and usage documentation
  are updated with the API.
- **Development review boundary**: EGM 0.1.1 reviewers were run as external,
  fresh-context, read-only implementation reviewers; EGM is not a runtime
  dependency or approval authority.

## Scenario Results

### Scenario A — Greenfield (`20261221-042225-638d16a7`)

- Completed and applied from the clean Spring Boot foundation; plan revision 1;
  tasks: requirements, architecture, planning, implementation, testing,
  documentation, review-correctness, review-security, release.
- Human approvals (4): design `59f4b7c8…`, plan `248a2a4f…`, high-impact
  implementation task `52a846d4…`, release `7834430f…`.
- Parallel read-only reviews ran together and joined at release. Output included
  create/redirect/stats APIs, JSON persistence, validation, collision handling,
  tests, OpenAPI, and usage docs; `make verify` passed when applied.
- Safe stop/resume: the review batch was interrupted with SIGINT
  (`workflow_stopped` `04:40:48.251588Z`), resumed (`workflow_started`
  `04:41:18.498135Z`), and the resumed review executions completed and joined at
  release.
- Earlier Scenario A workflow `20261221-035911-85ad4977` failed after three
  implementation attempts because sandboxed Gradle could not load
  `GradleWrapperMain`; it was preserved and not applied. The sandbox profile
  ancestor-metadata fix resolved it.
- A release attempt initially failed with provider permission denial
  (`Grep; Glob` outside workspace) and SpotBugs report parsing issue; fixes and a
  governed release recovery succeeded and were verified.

### Scenario B — Brownfield (`20261221-051336-75c09348`)

- Completed and applied from the Scenario A baseline; plan revision 1 was
  replanned to revision 2 after controlled `review:1:changes_required`.
- Controlled-fault attempts (labeled `CONTROLLED_FAULT`): implementation
  attempt 1 `verify_fail` (rolled back, retried with real provider), documentation
  attempts 1–2 `timeout`, and review-correctness attempt 1 `changes_required`.
  Real fallback execution: documentation attempt 3 via DeepSeek
  (`deepseek-v4.1-flash:1214-cloud`), labeled `REAL_PROVIDER`.
- Plan revision 2 initially proposed `high_impact=false` for the implementation
  task; the owner rejected it and required preserving the previously approved
  high-impact classification. Planning attempt 2 produced revision 2 with
  `implement-shortener` high-impact true; it was approved and the unchanged
  empty-diff implementation task was approved at revision 2.
- Human approvals (7) included design, plan rev 1, task rev 1, rejected plan
  rev 2, approved plan rev 2, task rev 2, and release; output was applied and
  verified. Earlier Scenario B workflow `20261221-050355-b29c5448` failed when a
  concurrent workspace/source edit changed the source repository during
  implementation; it was preserved and not applied.
- The separate out-of-scope fault workflow described as an optional demonstration
  in README/PRD was not executed; out-of-scope rollback/policy behavior is
  covered by deterministic tests and the controlled `verify_fail` rollback path.

### Scenario C — Ambiguous requirements (`20261221-064026-10d2f722`)

- Completed and applied from the verified Scenario B baseline; plan revision 1;
  tasks: requirements, impact, architecture, planning, implement-expiration,
  test-expiration, document-expiration, review-correctness, review-data-safety,
  release-readiness.
- Clarification checkpoint: five blocking questions were answered by the owner
  and recorded through the TTY clarification prompt: service-wide
  `shortener.link-ttl` with Spring duration syntax, default 30 days, inclusive
  `1m`–`365d`, invalid startup rejection, no per-link override/unlimited mode;
  fixed creation-time persisted expiry; existing/legacy records never expire;
  GET/HEAD `410 Gone` with no click/write; stats stay `200` with historical
  counts; records/codes/aliases permanently retained/reserved; nullable
  ISO-8601 UTC `expiresAt` in creation/stats responses; injectable clock; no new
  dependencies.
- Real provider failures: primary Claude returned real `429 usage_limit_reached`
  for requirements, impact, and architecture; those attempts correctly fell back
  to Ollama DeepSeek and are labeled `REAL_PROVIDER` (not controlled faults).
  Planning, implementation, testing, documentation, both reviews, and release ran
  on primary Claude Sonnet.
- Human approvals (4): design `e330229e…`, plan `5e152841…`, high-impact task
  `implement-expiration` `ac24edd4…`, release `31332a69…`. Output applied and
  verified; final shortener suite has 149 tests with 0 failures and 0 SpotBugs
  bugs.
- Safe stop/resume: SIGINT stops at `07:13:51.127847Z` (while awaiting the
  clarification answer) and `07:17:42.858645Z` (at the design approval
  checkpoint) each resumed safely (`07:14:17.159883Z`, `07:17:46.573582Z`) with
  state, pending checkpoint, and attempt budgets preserved.
- Superseded/failed Scenario C records preserved: `20261221-053743-02556682`
  (parallel clarification engine defect), `20261221-054711-1e696981` (stopped
  after clarification relay mapping error), `20261221-060450-ed040baf`
  (superseded after concurrent README commit changed source fingerprint),
  `20261221-061734-493c31ce` (implementation plan scope omitted existing tests,
  causing compilation verification failure), and `20261221-062923-8946716c`
  (superseded after concurrent `docs/ASSESSMENT.md` creation changed source
  fingerprint). None were applied.

## Generated Task Plans and Dependency Graphs

Every plan revision was validated by the engine (known dependencies, acyclic
DAG, required lifecycle tasks, valid skills and write scopes) and human-approved
before execution. The full sanitized generated planning artifacts and task
specifications are in [docs/evidence/plans.md](evidence/plans.md); the selected
sanitized execution records are in
[docs/evidence/execution-records.json](evidence/execution-records.json).

- **Scenario A (`20261221-042225-638d16a7`, rev 1):**
  `requirements -> architecture -> planning -> implementation -> testing ->
documentation -> {review-correctness, review-security} -> release`.
  `implementation` is high-impact; `testing` and `documentation` are mutating;
  the two read-only reviews run as a bounded parallel batch and join at release.
- **Scenario B (`20261221-051336-75c09348`, rev 1):** `requirements` and
  `impact` run in parallel and join at `architecture -> planning ->
implement-shortener -> test-shortener -> document-shortener ->
{review-correctness, review-security} -> release-readiness`. After the
  controlled `review-correctness` `changes_required` fault triggered replanning,
  the owner rejected the first revision-2 plan because it dropped
  `implement-shortener` `high_impact=true`; the regenerated revision 2 restored
  that classification and was approved:
  `architecture -> implement-shortener -> test-shortener ->
document-shortener -> {review-correctness, review-security} ->
release-readiness`.
- **Scenario C (`20261221-064026-10d2f722`, rev 1):** `requirements` and
  `impact` join at `architecture -> planning -> implement-expiration ->
test-expiration -> document-expiration -> {review-correctness,
review-data-safety} -> release-readiness`. `implement-expiration` is
  high-impact; `test-expiration` and `document-expiration` are mutating.

The sanitized export contains the task specifications (`depends_on`,
`write_scope`, `mutating`, `high_impact`), approvals, clarification decisions,
artifact hashes, and selected execution events from the three applied workflows.

## Human Approvals and Clarifications

All approval decisions were explicit owner decisions recorded by actor `human`
and bound to workflow, plan revision, kind, and subject hash; no approval was
autogenerated. Applied-workflow approvals:

| Workflow                     | Kind / task                 | Rev | Subject (prefix) | Decision                                          |
| ---------------------------- | --------------------------- | --: | ---------------- | ------------------------------------------------- |
| A `20261221-042225-638d16a7` | design / architecture       |   1 | `59f4b7c8`       | approved                                          |
| A                            | plan / planning             |   1 | `248a2a4f`       | approved                                          |
| A                            | task / implementation       |   1 | `52a846d4`       | approved                                          |
| A                            | release / release           |   1 | `7834430f`       | approved                                          |
| B `20261221-051336-75c09348` | design / architecture       |   1 | `11b63238`       | approved                                          |
| B                            | plan / planning             |   1 | `874922c9`       | approved                                          |
| B                            | task / implement-shortener  |   1 | `338b1d0d`       | approved                                          |
| B                            | plan / planning             |   2 | `9d8d3a4b`       | **rejected** (restore high-impact classification) |
| B                            | plan / planning             |   2 | `f3642ea0`       | approved                                          |
| B                            | task / implement-shortener  |   2 | `e3b0c442`       | approved (empty diff, unchanged content)          |
| B                            | release / release-shortener |   2 | `6d9fa48d`       | approved                                          |
| C `20261221-064026-10d2f722` | design / architecture       |   1 | `e330229e`       | approved                                          |
| C                            | plan / planning             |   1 | `5e152841`       | approved                                          |
| C                            | task / implement-expiration |   1 | `ac24edd4`       | approved                                          |
| C                            | release / release-readiness |   1 | `31332a69`       | approved                                          |

Scenario C clarification answers were recorded as a human clarification round
(requirements, 5 answers) in state/events; they were relayed through the TTY
prompt after the owner issued them. Historical failed workflows retain their
earlier approval records and were never applied.

## Failure, Retry, Fallback, Rollback, and Recovery Analysis

- **Gradle wrapper infrastructure failure (A `20261221-035911-85ad4977`)**:
  three implementation attempts failed verification with sandboxed
  `ClassNotFoundException: GradleWrapperMain`; preserved and not applied. Root
  cause was the sandbox denying metadata reads of `/Users` ancestors needed by
  the JVM/Gradle wrapper; fixed with metadata-ancestor allowances and baseline
  sandbox verification.
- **Provider permission denial and SpotBugs parse issue (A release)**: release
  attempt 1 was denied `Grep; Glob` outside the workspace and SpotBugs reported
  zero classes; fixed with bounded prompt/workspace guidance, preflight
  workspace-search check, and XML SpotBugs reporting; governed resume of the
  failed release task succeeded on attempt 2.
- **Concurrent source change (B `20261221-050355-b29c5448`)**: source repository
  changed during implementation attempt 2; rollback occurred and workflow failed
  with `source_repository_changed`; preserved. This motivated explicit
  ownership locking and source-fingerprint checks before provider dispatch.
- **Controlled faults and fallback (B `20261221-051336-75c09348`)**:
  implementation attempt 1 `verify_fail` rolled back; documentation attempts 1–2
  `timeout` exhausted primary and scheduled one fallback attempt (real DeepSeek
  a3 succeeded); review-correctness attempt 1 `changes_required` triggered a
  bounded replan to revision 2. The rejected plan revision 2 and the subsequent
  approved revision are both preserved in state/events.
- **Scenario C superseded failures**:
    - `20261221-053743-02556682`: open questions from one parallel seed task
      discarded a sibling result and left `impact` running; fixed by processing
      all batch results and recovering stranded tasks. Regression tests cover
      sibling preservation and non-overwriting pending clarifications.
    - `20261221-054711-1e696981`: clarification relay mapped one answer to the
      wrong question and lost a parallel pending clarification; stopped before
      approval and superseded.
    - `20261221-060450-ed040baf`: user commit `c78ce04` changed README/orchestrator
      README during the workflow; source fingerprint invalidated the paused
      workflow; superseded.
    - `20261221-061734-493c31ce`: implementation write scope omitted existing tests;
      real fallback attempt changed `Link` construction and broke
      `LinkStoreTest`, failing verification with attempts exhausted; preserved.
    - `20261221-062923-8946716c`: concurrent `docs/ASSESSMENT.md` creation changed
      the source fingerprint before design approval; superseded.
- **Real provider rate limiting**: Scenario C observed primary Claude
  `api_error_status=429`, `usage_limit_reached`, on requirements, impact, and
  architecture. It was treated as unavailable, retried within primary budget,
  and fell back to real DeepSeek; all attempts are `REAL_PROVIDER`, distinct from
  `CONTROLLED_FAULT`.
- **Rollback**: controlled `verify_fail`, source-change policy failure, and
  out-of-scope policy checks roll back workspace changes and are recorded as
  rollback events; mutating tasks are checked against write scope/protected paths
  before verification. EGM fixes also made local policy/security/limit failures
  non-recoverable on failed-workflow resume while retaining the owner-approved
  provider-permission-denial recovery path exercised on Scenario A.
- **Recovery**: governed recovery resumes only failed tasks with remaining
  attempt budget; Scenario A release recovery succeeded with attempt 2 while
  preserving completed tasks. Attempts, approvals, artifacts, and history are
  never reset or rewritten.

## Reliability Metrics

The metrics below were produced by `./orchestrator/bin/orchestrator metrics`
from all recorded `var/workflows/*/events.jsonl` after the EGM fixes. They include
all historical preserved workflows (completed, failed, stopped/superseded) and
recorded human approval wait time in end-to-end latency; they are not a
successful-only benchmark.

**Definitions and denominators (implemented):**

- Workflow success rate: completed workflows / terminal (completed + failed)
  workflows; `N/A` when none terminal.
- Task success rate: final completed task outcomes / (completed + failed final
  task outcomes); final outcome per task key.
- Retry/fallback/rollback frequency: terminal workflows with at least one such
  event / terminal workflows; raw event counts also reported.
- MTTR: mean elapsed time from the first `recovery_started` to matching
  `recovery_completed` for successful recoveries; recovery IDs are retained
  until task success; unrecovered recoveries are counted separately.
- End-to-end latency: mean workflow start to terminal completion/failure,
  including human wait time.
- Origins: task attempts and workflows separated into `REAL_PROVIDER`,
  `MOCK`, and `CONTROLLED_FAULT`; attempt dedup key is
  `(task, plan revision, attempt)`.

| Metric                                              |                                 Observed value |
| --------------------------------------------------- | ---------------------------------------------: |
| Workflows / terminal / completed / failed           |                                 10 / 7 / 3 / 4 |
| Success rate                                        |                                 3/7 = 0.428571 |
| Tasks completed / failed / task success rate        |                      48 / 3 / 48÷51 = 0.941176 |
| Retry workflows / events / frequency                |                        6 / 25 / 6÷7 = 0.857143 |
| Fallback workflows / events / frequency             |                        4 / 20 / 4÷7 = 0.571429 |
| Rollback workflows / events / frequency             |                         4 / 7 / 4÷7 = 0.571429 |
| MTTR / recovered / unrecovered recoveries           |                            1587.87 s / 18 / 27 |
| End-to-end latency (mean over 7 terminal workflows) |                                      4757.53 s |
| Task attempts / attempts by origin                  | 107; `REAL_PROVIDER` 102, `CONTROLLED_FAULT` 5 |
| Workflows by origin / controlled-fault workflows    |                         `REAL_PROVIDER` 10 / 2 |
| Infrastructure failures                             |                                              0 |

Historical metric caveats: earlier workflow events were not rewritten, so
historical pre-fix recovery IDs and unfinished/stopped workflows contribute to
`unrecovered_recoveries`, MTTR, and workflow-success denominators; the early A
wrapper failure was recorded as `verify_fail` rather than `infrastructure` in
its original events, so `infrastructure_failures` is 0 despite the documented
failure analysis. The metrics code now uses terminal-only frequency
denominators, deduplicated attempts, final task outcomes, and reused recovery
IDs for subsequent runs. Scenario B's controlled-fault attempts are the 5
`CONTROLLED_FAULT` attempts; deterministic mock tests run in Go memory and are
not counted as workflow executions. No shortener business functionality was
implemented manually; orchestrator EGM fixes and documentation reconciliation
were engineering changes outside the scenario provider workflows and are labeled
as such.

## Parallel execution evidence

### Evidence scope and method

This section uses the three completed real-provider workflows that were applied:

- Scenario A (greenfield): `20261221-042225-638d16a7` — provider `claude`, origin `REAL_PROVIDER`, completed `2026-12-21T04:55:37Z`.
- Scenario B (brownfield): `20261221-051336-75c09348` — provider `claude`, origin `REAL_PROVIDER`, completed `2026-12-21T05:36:43Z`, plan revisions 1 and 2.
- Scenario C (ambiguous requirements): `20261221-064026-10d2f722` — provider `claude`, origin `REAL_PROVIDER`, completed `2026-12-21T14:21:56Z`, plan revision 1.

Evidence was read from the recorded workflow files under `var/workflows/`:
`events.jsonl` (`task_started`, `task_completed`, `retry`, `fallback`, `rollback`,
`replan`, `verification`, `approval`, `workflow_stopped`), `state.json` task
specifications (including `mutating` and plan revision), and `provider/*.stdout.json`.
The sanitized export of selected workflow events and metrics is
[docs/evidence/execution-records.json](evidence/execution-records.json).
No mock executions occur in the three applied workflows; deterministic mock tests are
excluded from every interval below. Existing `orchestrator metrics` origin
separation (`REAL_PROVIDER` / `CONTROLLED_FAULT` / `MOCK`) is used to classify
execution; concurrency and overlap are derived from the same recorded event
timestamps and `duration_ms` fields because `orchestrator metrics` does not
currently expose concurrency or overlap metrics.

**Timestamp method and limitations**

- `task_started` event time is the scheduler dispatch time. For ordinary tasks
  the provider invocation begins immediately after dispatch.
- Provider execution intervals below are derived as
  `[task_started time, task_started time + recorded provider duration_ms]`.
  The duration is normally the provider process runtime recorded in
  `task_completed` detail (milliseconds); for the parallel pairs in this report
  it comes from that recorded `duration_ms` field, not an estimate from
  wall-clock completion. For approval-finalized tasks whose `task_completed`
  detail omits `duration_ms`, the raw provider stdout envelope `duration_ms` is
  used where explicitly noted.
- There is no separate `provider_started`/`provider_finished` event timestamp.
  Exact provider subprocess start/end therefore cannot be independently
  established from events alone. As a consistency check, the raw provider
  stdout files for these non-release tasks were written 42–433 ms after the
  derived end times (for example, requirements 58 ms, impact 50 ms, Scenario A
  review-correctness 95 ms, review-security 87 ms, Scenario B revision-2
  review-correctness 68 ms, review-security 62 ms), so the derived intervals
  are reliable at sub-second resolution. The release task is excluded from
  provider-interval claims because the engine runs sandboxed `make verify`
  before invoking the provider; its raw output appeared ~12–14 s after
  dispatch+duration.
- `task_completed` event time is not provider finish time for parallel batches:
  the engine processes a batch only after all tasks in it finish. It is also
  after human approval for approval-gated tasks. Using `task_completed` to
  measure provider overlap would materially overstate overlap/waiting; it is
  used only for dependency and serialization evidence.
- Scenario A's review tasks were first dispatched at
  `2026-12-21T04:40:41.102851Z` / `.110891Z` and interrupted by `SIGINT`
  (`workflow_stopped` at `04:40:48.251588Z`); those aborted attempts have no
  completed provider output and are excluded. The resumed executions
  (`04:41:18.538846Z` / `.547647Z`) are the actual completed provider intervals
  reported below.

### Overlap Gantt chart

Times are UTC on 2026-12-21. Bars are rounded to whole seconds for display;
the exact millisecond timestamps are in the interval table below.

```mermaid
gantt
    title Completed-workflow provider execution overlap (UTC, display rounded to seconds)
    dateFormat YYYY-MM-DD HH:mm:ss
    axisFormat %H:%M:%S
    section Scenario A reviews (20261221-042225-638d16a7)
    review-correctness a1 :a1, 2026-12-21 04:41:19, 2026-12-21 04:42:24
    review-security a1 :a2, 2026-12-21 04:41:19, 2026-12-21 04:42:06
    section Scenario B seed tasks (20261221-051336-75c09348)
    requirements a1 :b1, 2026-12-21 05:15:35, 2026-12-21 05:16:21
    impact a1 :b2, 2026-12-21 05:15:35, 2026-12-21 05:16:34
    section Scenario B revision 2 reviews (20261221-051336-75c09348)
    review-correctness a1 :c1, 2026-12-21 05:34:27, 2026-12-21 05:35:07
    review-security a1 :c2, 2026-12-21 05:34:27, 2026-12-21 05:35:05
    section Scenario C reviews (20261221-064026-10d2f722)
    review-correctness a1 :d1, 2026-12-21 14:05:02, 2026-12-21 14:06:04
    review-data-safety a1 :d2, 2026-12-21 14:05:02, 2026-12-21 14:05:42
```

### Actual task and provider execution intervals

| Workflow                              | Task (attempt)                  | Origin / profile / model                    | `task_started` (scheduler dispatch, UTC) | Recorded provider duration | Derived provider interval (UTC)     | `task_completed` event (UTC) |
| ------------------------------------- | ------------------------------- | ------------------------------------------- | ---------------------------------------- | -------------------------: | ----------------------------------- | ---------------------------- |
| Scenario A `20261221-042225-638d16a7` | requirements a1                 | REAL_PROVIDER / primary / claude-sonnet-5-5 | `04:23:58.613236`                        |                  32,996 ms | `04:23:58.613236`–`04:24:31.609236` | `04:24:31.697627`            |
| Scenario A `20261221-042225-638d16a7` | review-correctness a1 (resumed) | REAL_PROVIDER / primary / claude-sonnet-5-5 | `04:41:18.538846`                        |                  65,196 ms | `04:41:18.538846`–`04:42:23.734846` | `04:42:23.881006`            |
| Scenario A `20261221-042225-638d16a7` | review-security a1 (resumed)    | REAL_PROVIDER / primary / claude-sonnet-5-5 | `04:41:18.547647`                        |                  47,695 ms | `04:41:18.547647`–`04:42:06.242647` | `04:42:23.930123`            |
| Scenario B `20261221-051336-75c09348` | requirements a1                 | REAL_PROVIDER / primary / claude-sonnet-5-5 | `05:15:35.415857`                        |                  45,134 ms | `05:15:35.415857`–`05:16:20.549857` | `05:16:33.962091`            |
| Scenario B `20261221-051336-75c09348` | impact a1                       | REAL_PROVIDER / primary / claude-sonnet-5-5 | `05:15:35.423771`                        |                  58,440 ms | `05:15:35.423771`–`05:16:33.863771` | `05:16:33.999089`            |
| Scenario B `20261221-051336-75c09348` | review-correctness a1 (rev 2)   | REAL_PROVIDER / primary / claude-sonnet-5-5 | `05:34:26.902437`                        |                  39,704 ms | `05:34:26.902437`–`05:35:06.606437` | `05:35:06.714387`            |
| Scenario B `20261221-051336-75c09348` | review-security a1 (rev 2)      | REAL_PROVIDER / primary / claude-sonnet-5-5 | `05:34:26.910374`                        |                  38,136 ms | `05:34:26.910374`–`05:35:05.046374` | `05:35:06.748223`            |
| Scenario C `20261221-064026-10d2f722` | review-correctness a1           | REAL_PROVIDER / primary / claude-sonnet-5-5 | `14:05:02.308`                           |                  61,516 ms | `14:05:02.308`–`14:06:03.824`       | `14:06:03.937`               |
| Scenario C `20261221-064026-10d2f722` | review-data-safety a1           | REAL_PROVIDER / primary / claude-sonnet-5-5 | `14:05:02.316`                           |                  39,579 ms | `14:05:02.316`–`14:05:41.895`       | `14:06:03.977`               |

All times are UTC on 2026-12-21; the date is omitted in the table for
readability.

### Maximum observed concurrency and overlapping duration

A sweep of the derived real-provider intervals across the three completed applied workflows
found a **maximum observed concurrency of 2** — never more than two provider
executions overlapped. This matches the scheduler's bounded read-only batch
limit and exclusive mutating-task rule.

| Overlapping pair                              | Workflow             | Overlap interval (UTC)              | Overlapping duration |
| --------------------------------------------- | -------------------- | ----------------------------------- | -------------------: |
| requirements a1 + impact a1                   | Scenario B rev 1     | `05:15:35.423771`–`05:16:20.549857` |      **45.126086 s** |
| review-correctness a1 + review-security a1    | Scenario A (resumed) | `04:41:18.547647`–`04:42:06.242647` |      **47.695000 s** |
| review-correctness a1 + review-security a1    | Scenario B rev 2     | `05:34:26.910374`–`05:35:05.046374` |      **38.136000 s** |
| review-correctness a1 + review-data-safety a1 | Scenario C rev 1     | `14:05:02.316`–`14:05:41.895`       |      **39.579000 s** |

Maximum single-pair overlap was **47.695 s** (Scenario A reviews). Total
pairwise provider overlap across these completed workflows was
**170.536086 s** (A/B 130.957086 s + Scenario C reviews 39.579 s). Controlled-fault attempts and mock tests contribute zero
provider overlap and are excluded.

### Evidence that downstream tasks waited for dependencies

The engine dispatches a downstream task only after every dependency is `done`.
Recorded boundary events confirm the waits:

| Workflow         | Dependency edge                                    | Prerequisite completion evidence                                                             | Downstream dispatch                                                     | Wait after last declared dependency |
| ---------------- | -------------------------------------------------- | -------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------- | ----------------------------------- |
| Scenario A       | requirements → architecture                        | requirements `task_completed` `04:24:31.697627`                                              | architecture `task_started` `04:24:31.707725`                           | 10.098 ms                           |
| Scenario B rev 1 | requirements + impact → architecture               | requirements `05:16:33.962091`; impact `05:16:33.999089`                                     | architecture `task_started` `05:16:34.008204`                           | 9.115 ms                            |
| Scenario B rev 2 | implementation + testing + documentation → reviews | implementation `05:33:23.921887`; testing `05:33:59.561028`; documentation `05:34:26.894502` | review-correctness `05:34:26.902437`; review-security `05:34:26.910374` | 7.935 ms / 15.872 ms                |
| Scenario B rev 2 | all plan tasks → release                           | review-correctness `05:35:06.714387`; review-security `05:35:06.748223`                      | release-shortener `05:35:06.758277`                                     | 10.054 ms                           |
| Scenario A       | all plan tasks → release                           | review-correctness `04:42:23.881006`; review-security `04:42:23.930123`                      | release `04:42:23.940183`                                               | 10.060 ms                           |
| Scenario C       | document-expiration → reviews                      | document-expiration `14:05:02.299`                                                           | review-correctness `14:05:02.308`; review-data-safety `14:05:02.316`    | 8.5 ms / 16.5 ms                    |
| Scenario C       | all plan tasks → release                           | review-correctness `14:06:03.937`; review-data-safety `14:06:03.977`                         | release-readiness `14:06:03.985`                                        | 8.6 ms                              |

The parallel seed pair in Scenario B is also bounded by the dependency barrier:
architecture was dispatched only after both `requirements` and `impact` emitted
`task_completed`; the last provider execution (`impact`) ended at the derived
`05:16:33.863771`, before architecture dispatch `05:16:34.008204`. For the
parallel review pairs, each review completed its own provider execution before
its `task_completed` event; both were required before `release`/`release-shortener`
was dispatched.

### Evidence that mutating tasks were serialized

Task specs from `state.json` mark `implementation`, `testing`, and
`documentation` as `mutating: true`. The scheduler runs one mutating task at a
time; recorded dispatch/completion windows are strictly non-overlapping, and
each next task starts immediately after the previous terminal event:

| Workflow         | Mutating task                    | Scheduler dispatch (`task_started`) | Terminal event (`task_completed`) | Next task dispatch                                               |                  Gap |
| ---------------- | -------------------------------- | ----------------------------------- | --------------------------------- | ---------------------------------------------------------------- | -------------------: |
| Scenario A       | implementation                   | `04:34:55.553955`                   | `04:37:02.379923`                 | testing `04:37:02.388573`                                        |             8.650 ms |
| Scenario A       | testing                          | `04:37:02.388573`                   | `04:39:49.076648`                 | documentation `04:39:49.084668`                                  |             8.020 ms |
| Scenario A       | documentation                    | `04:39:49.084668`                   | `04:40:41.094896`                 | read-only reviews `04:40:41.102851`                              |             7.955 ms |
| Scenario B rev 1 | implement-shortener a2           | `05:22:14.489039`                   | `05:23:43.699269`                 | test-shortener `05:23:43.707227`                                 |             7.958 ms |
| Scenario B rev 1 | test-shortener                   | `05:23:43.707227`                   | `05:25:31.732730`                 | document-shortener attempts `05:25:31.745335` onward             |            12.605 ms |
| Scenario B rev 1 | document-shortener a3 (fallback) | `05:25:31.816571`                   | `05:26:09.573328`                 | review-correctness/review-security `05:26:09.581157` / `.589212` | 7.829 ms / 15.884 ms |
| Scenario B rev 2 | implementation                   | `05:32:18.381836`                   | `05:33:23.921887`                 | testing `05:33:23.929895`                                        |             8.008 ms |
| Scenario B rev 2 | testing                          | `05:33:23.929895`                   | `05:33:59.561028`                 | documentation `05:33:59.570094`                                  |             9.066 ms |
| Scenario B rev 2 | documentation                    | `05:33:59.570094`                   | `05:34:26.894502`                 | read-only reviews `05:34:26.902437`                              |             7.935 ms |
| Scenario C       | implement-expiration a1          | `13:57:41.759`                      | `14:01:56.693`                    | test-expiration `14:01:56.701`                                   |               8.0 ms |
| Scenario C       | test-expiration a1               | `14:01:56.701`                      | `14:04:02.961`                    | document-expiration `14:04:02.969`                               |               8.0 ms |
| Scenario C       | document-expiration a1           | `14:04:02.969`                      | `14:05:02.299`                    | read-only reviews `14:05:02.308`                                 |               9.0 ms |

No mutating task overlaps another provider execution or another mutating task's
scheduler window. The next mutating task begins only after the preceding task's
verification/checkpoint (and approval when high-impact) completes. For example,
Scenario A testing's recorded provider duration ended at `04:39:36.436`
before documentation dispatched at `04:39:49.085`; Scenario B revision-2
implementation dispatched at `05:32:18.382` and its raw provider window ended at
`05:32:26.549`, well before testing dispatched at `05:33:23.930`.

### Controlled-fault, fallback, and mock distinction

- **Controlled fault attempts (Scenario B rev 1):** `implement-shortener` a1
  (`injected_fault=verify_fail`, dispatch `05:22:14.380043`),
  `document-shortener` a1/a2 (`injected_fault=timeout`, dispatch
  `05:25:31.745335` / `.779839`), and `review-correctness` a1
  (`injected_fault=changes_required`, dispatch `05:26:09.581157`) are
  `CONTROLLED_FAULT` executions. They have no provider stdout file and no real
  provider execution interval; the timeout attempts immediately schedule the
  fallback attempt. In particular, `review-correctness` a1's `task_completed`
  event at `05:26:47.911660` has `duration_ms=0`,
  `model=controlled_fault`, and reflects batch synchronization with the sibling
  `review-security` provider call — it is **not** a 38.33 s provider execution.
- **Fallback actual provider execution:** `document-shortener` a3
  (`profile=fallback`, model `deepseek-v4.1-flash:1214-cloud`, origin
  `REAL_PROVIDER`) ran from `05:25:31.816571` for recorded `duration_ms=23501`
  (derived interval `05:25:31.816571`–`05:25:55.317571`, completed
  `05:26:09.573328`). This is real provider execution and is included in the
  serialization evidence, not a controlled fault.
- **Sibling review in Scenario B rev 1:** `review-security` a1 was a real
  primary provider execution (`REAL_PROVIDER`, claude-sonnet-5-5), dispatch
  `05:26:09.589212`, raw provider output `duration_ms=37912` (derived interval
  `05:26:09.589212`–`05:26:47.501212`; raw output written `05:26:47.880`).
  No `task_completed` event is present because the sibling controlled-fault
  review triggered replanning to revision 2 before this batch's result was
  processed; it is not counted as a completed provider interval in the overlap
  totals.
- **Mock tests:** no `MOCK` provider executions exist in the three completed
  applied workflows; all three used `provider=claude` with real-provider origin
  (plus the Scenario B controlled-fault attempts above). Deterministic mock
  provider tests in the Go test suite are separate and are not included in these
  timestamps, concurrency, or overlap figures.

### Evidence limits

The orchestrator records dispatch (`task_started`), provider runtime duration
(`duration_ms`), task completion (`task_completed`), verification, approvals,
and lifecycle transitions, but it does not record an independent
`provider_started` or `provider_finished` timestamp. The provider intervals and
overlap values above are therefore derived from recorded dispatch timestamps
plus recorded provider durations; their sub-second reliability is cross-checked
against raw provider output write times, but exact subprocess start/end times
cannot be established from the event log alone. Gantt bars are rounded to
seconds for rendering. Parallel figures cover the three completed applied workflows; in-progress,
stopped, failed/superseded, and mock runs are excluded from the overlap
figures and are listed in the failure analysis above.

## Verification and Test Results

Final post-EGM verification (all commands run from the repository root unless
noted):

- `make verify` — **exit 0**. Orchestrator: gofmt check, `go vet ./...`,
  `go test -race ./...` (all packages pass), coverage (64.3% statements overall),
  build. Shortener: Gradle `clean :shortener:build` — 149 JUnit 5 tests, 0
  failures/errors/skips; Spotless check; SpotBugs main/test 0 bugs; JaCoCo
  report; bootJar/build successful.
- `./orchestrator/bin/orchestrator preflight` — **exit 0** for primary
  (`claude --model sonnet`) and fallback (`deepseek-v4.1-flash:1214-cloud`)
  profiles after the sandbox-profile fix: auth/schema, session tool/MCP/plugin/
  hook restrictions, outside-workspace read/write denials, workspace search,
  clean cancellation, and all sandbox probes passed; records saved under
  `var/preflight.json`.
- `make smoke` (`RUN_PROVIDER_SMOKE=1 go test ./internal/provider -run
TestProviderSmokeReadOnly -v`) — **exit 0**; primary and fallback read-only
  probes passed.
- `cd orchestrator && RUN_SANDBOX_VERIFY=1 go test ./internal/workspace -run
TestSandboxBaselineVerify -v` — **PASS** in 153.4 s with the inline sandbox
  profile.
- Scenario acceptance: Scenario A, B, and C applied outputs were each verified;
  final shortener output passes all deterministic gates; no mock or simulated
  output was applied to the repository. EGM review tests added for the fixes
  also pass under `make verify`.

## Independent EGM Implementation Review

**Provenance:** native EGM 0.1.1 reviewer agents
`egm-implementation-readiness` and `egm-zoom-out` were invoked in two fresh,
read-only contexts with the implementation diff against planning commit
`7cb9de9` and the repository/docs as inputs. The full `egm-review` lifecycle was
not run; EGM is external and optional and was not used by the orchestrator
runtime or as an approval authority. Findings were triaged and fixed as ordinary
authorized engineering work.

**Implementation-readiness reviewer:** 3 Blockers, 5 Major, 5 Nits.

- Blockers fixed: (1) sandbox profile was written inside writable cache and
  reloaded with `-f`; now passed inline with `sandbox-exec -p` and never written
  to cache; (2) workspace Git resolved `.git` through agent-writable workspace
  files; engine Git now uses explicit `--git-dir`/`--work-tree`,
  `core.fsmonitor=false`, and the sandbox denies `.git` writes; (3) resume could
  run unsandboxed warm-up when a writable marker was deleted; resume no longer
  runs unsandboxed warm-up.
- Majors fixed: parallel high-impact tasks run alone (no pending-checkpoint
  overwrite/deadlock); downstream clarification resets the rerun task's budget
  and uses collision-free artifact paths; nonzero provider exits parse the
  structured envelope and use structured fields before stderr fallback; local
  policy/security/limit/infrastructure failures are non-recoverable on failed
  workflow resume (owner-approved provider-permission-denial recovery remains);
  plan approval summaries now show write scopes, high-impact flags, and
  objectives.
- Nits fixed: recovery-ID reuse/first-start MTTR, terminal-only frequency
  denominators, incomplete final JSONL line tolerance, tail-preserving failure
  feedback, forward-only shortener store documentation, and status/docs
  reconciliation (this report). Lower-risk code-style nits (dead-code removal
  and helper deduplication) were not refactored to avoid scope creep.

**Zoom-out reviewer:** 0 Blockers, 5 Major, 7 Nits.

- Majors fixed: this report now contains the missing full assessment sections;
  PRD/PLAN/DECISIONS/README statuses and scenario scope were reconciled with
  actual implementation; provider runtime and preflight arguments share one
  builder; `firstModel` now prefers non-Haiku model keys; documentation was
  updated with verified forward-only/expiration/retention limitations and
  protected/redaction lists were aligned.
- Remaining documentation duplication/nits are non-functional and documented
  here rather than expanding scope.

## Security Boundaries

- Provider subprocesses run one-shot with an allowlisted environment, isolated
  fallback HOME/config, redacted output, no shell tool, no MCP servers, and
  preflight-proven read-only/mutating tool restrictions and canaries.
- Workspace copies isolate main-tree changes; engine Git commands use explicit
  workspace Git directories with hooks/fsmonitor disabled; protected paths,
  write scopes, secret scanning, read-only integrity, and source fingerprints
  are enforced before verification/apply.
- Agent-written verification runs under macOS `sandbox-exec` with the profile
  passed inline, external network denied (except limited loopback/JVM needs),
  Ollama port denied, writes confined to workspace/cache/temp with `.git` writes
  denied, and metadata-ancestor read allowances required for Gradle/JVM.
- Human approval tokens are generated per checkpoint, stored outside workspace,
  and bind workflow/revision/kind/subject/task; clarifications require the
  operator TTY. Local JSON/JSONL state is local audit/traceability, not WORM,
  RBAC, or distributed immutability.

## Risks, Trade-offs, and Limitations

- Prototype scope: local single-writer state, no HTTP/dashboard/database/queue,
  no distributed locking, no authentication/rate limiting/body-size limit, no
  production deployment.
- Shortener limitation: store format is forward-only (older binaries reject
  entries containing `expiresAt` after an upgraded write); expired records are
  retained forever, so the JSON store grows and codes/aliases remain reserved;
  expiration uses the wall clock (backward clock steps can revive an expired
  link); aliases are anonymous first-come-first-served and can be squatted.
- Sandbox limits: `sandbox-exec` is deprecated and allows by default with
  targeted denials; the workspace copy is not an OS security boundary; after
  `apply`, reviewed code runs like ordinary repository code.
- Provider behavior is nondeterministic and quota-dependent: Scenario C
  experienced real Claude 429 failures and used the real fallback; approval
  latency is included in end-to-end metrics. Real runs are macOS-only.
- Scope/documentation limitations: the separate Scenario B out-of-scope fault
  workflow was not run as its own workflow (policy rollback is covered by tests
  and controlled fault paths); EGM review used document-reviewer agents on code
  rather than a native code-review lifecycle; historical metrics retain pre-fix
  accounting artifacts; no intermediate commits or pushes were made in the
  source assessment repository. The destination submission repository contains
  two commits (`planning`, `implementation`) and is published to the private
  `url-zyp` GitHub repository.
- Verification scope: the original source working tree had no implementation
  commit; fresh-checkout setup verification was performed in the destination
  submission repository (see Submission Verification below). `make verify`,
  preflight, smoke, link/whitespace/symlink checks, and sandbox integration were
  run on the final source working tree as well.
- Manual vs agentic provenance: all shortener business functionality was
  produced by provider workflows and applied after release approval. The
  orchestrator security/reliability fixes from EGM findings and the final
  documentation reconciliation were applied directly by the supervising coding
  agent after the scenario workflows; they are not presented as scenario
  provider executions.

## Submission Verification

After transferring the assessment to the clean destination repository with two
commits (`planning`, `implementation`), verification was run in the destination
and in a fresh clone of it on 2026-12-21:

- `make verify` in the destination: exit 0; Go gofmt/vet/race/coverage/build
  (64.3% statement coverage, 67 top-level test functions), Gradle
  `:shortener:clean :shortener:build` with 149 JUnit 5 tests (0
  failures/errors/skips), Spotless, SpotBugs (0 bugs; 15 main classes, 8 test
  classes), JaCoCo (99.0% line, 98.9% branch, 99.5% instruction), and bootJar.
- Fresh clone `git clone` + `make install-hooks && make verify`: exit 0 with the
  same gates and results, proving the destination is self-contained.
- Fresh-clone deterministic mock scenario:
  `./orchestrator/bin/orchestrator run --request @scenarios/greenfield.md --provider mock --mock-script <temp-script>`
  exited 0 and persisted a `MOCK` workflow awaiting the design approval
  checkpoint with the pending token printed for the operator; runtime data
  remained under gitignored `var/`.
- Markdown link validation across README/docs/skills found 0 missing links; the
  eight `.claude/skills/<name>` relative symlinks resolve to the canonical
  `.agents/skills/<name>` directories; `git diff --cached --check` and conflict
  marker checks passed; secret/sensitive-content inspection of the tracked tree
  and sanitized evidence found no credentials, tokens, prompts/transcripts, or
  absolute machine-specific paths.
- Destination tree contains no `var/`, workspaces/checkpoints, build outputs,
  Gradle caches, nested copy of the source repository, or source `.git`
  directory.

## Reproduction Instructions

```sh
make build
./orchestrator/bin/orchestrator preflight
# Scenario A (from the clean baseline)
./orchestrator/bin/orchestrator run --request @scenarios/greenfield.md
./orchestrator/bin/orchestrator resume <workflow-id>
./orchestrator/bin/orchestrator apply <workflow-id>
make verify
# Scenario B (from the verified A baseline)
./orchestrator/bin/orchestrator run --request @scenarios/brownfield.md \
  --inject-fault implementation:1:verify_fail \
  --inject-fault documentation:1:timeout \
  --inject-fault documentation:2:timeout \
  --inject-fault documentation:3:timeout \
  --inject-fault review:1:changes_required
./orchestrator/bin/orchestrator resume <workflow-id>
./orchestrator/bin/orchestrator apply <workflow-id>
make verify
# Scenario C (from the verified B baseline)
./orchestrator/bin/orchestrator run --request @scenarios/ambiguous.md
./orchestrator/bin/orchestrator resume <workflow-id>   # TTY clarification prompt
./orchestrator/bin/orchestrator resume <workflow-id>
./orchestrator/bin/orchestrator apply <workflow-id>
make verify
```

Approve/reject checkpoints with the exact commands and per-checkpoint token
printed by `status` or the awaiting message; `resume` without a TTY consumes a
recorded decision and stops at the next mandatory checkpoint. Runtime records are
preserved under gitignored `var/`; review them with `orchestrator status <id>`
and `orchestrator metrics` from the repository root. The original source
assessment repository was not pushed and had no remote configured; this
submission repository is the private `url-zyp` GitHub repository. Sanitized
evidence for fresh-checkout review is in
[docs/evidence/plans.md](evidence/plans.md) and
[docs/evidence/execution-records.json](evidence/execution-records.json).
