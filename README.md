# Zyp — Agentic URL Shortener Assessment

Zyp is a working prototype of a lightweight agentic software-engineering
orchestrator (Go) and the URL shortener (Java 21 / Spring Boot) it was
demonstrated against through three real-provider scenarios: greenfield,
brownfield, and ambiguous requirements.

The orchestrator turns a requirement into a reviewable engineering outcome:
requirements interpretation and ambiguity detection, architecture and brownfield
impact analysis, task decomposition with a validated dependency graph, bounded
parallel read-only execution with joins, sequential mutating execution, human
approval and clarification checkpoints, deterministic verification and policy
gates, persistent local state and audit events, bounded retries, eligible-failure
provider fallback, Git checkpoints and rollback, safe stop/resume, and bounded
dynamic replanning. Deterministic code owns scheduling, state transitions,
approvals, retry budgets, policy checks, verification, audit events, and metrics;
coding agents only reason, design, plan, implement, review, and document.

The single final assessment report is [docs/ASSESSMENT.md](docs/ASSESSMENT.md).
Minimal sanitized workflow evidence (generated task plans and key execution
records) is in [docs/evidence/plans.md](docs/evidence/plans.md) and
[docs/evidence/execution-records.json](docs/evidence/execution-records.json).
The orchestrator's standalone documentation, written for future extraction as
**Detent**, is [orchestrator/README.md](orchestrator/README.md).

Run every command in this README from the repository root (the directory
containing this file, such as `url-zyp` after cloning); all paths are relative to
that root. Runtime state is written under the gitignored `var/` directory and is
never committed.

## Technology stack

- **`orchestrator/`**: Go standard-library module `assessment/orchestrator`, one
  CLI executable (`orchestrator`), no third-party dependencies.
- **`shortener/`**: Java 21, Spring Boot 3.5, Gradle Wrapper (`:shortener`), JUnit
  5, Spotless, SpotBugs, JaCoCo, port 8082.
- Local JSON workflow state and JSONL execution events under gitignored `var/`.
- Git-backed isolated workspace copies under `var/workspaces/<id>` (Git directory
  outside the copy at `var/workspaces/<id>.git`) for checkpoints, diffs, rollback,
  and approved apply.
- Shared Markdown lifecycle skills in `.agents/skills/` with relative Claude
  symlinks in `.claude/skills/`; `CLAUDE.md` imports `AGENTS.md`.
- One Claude Code one-shot `-p` provider path: primary Claude Sonnet
  (`claude --model sonnet`), fallback Claude through Ollama
  (`ollama launch claude --model deepseek-v4.1-flash:1214-cloud --yes -- ...`), and
  a deterministic mock provider for tests/dry runs.

The two applications are independent and share no compile-time dependency. The
root Gradle project only holds shared Java build configuration for `shortener`.

## Prerequisites

- Go matching `orchestrator/go.mod` (Go 1.27.4 locally)
- Java 21 (Gradle enforces the toolchain; `.java-version` pins jenv locally)
- GNU Make and Git
- The Gradle Wrapper (`./gradlew`); no system Gradle is required
- For real-provider runs and smoke tests: `claude` (Claude Code) with an existing
  Claude subscription login and `ollama` with existing Ollama Cloud
  authentication. No Anthropic API key or Codex CLI is required.
- Real-provider and sandboxed verification runs are macOS-only
  (`/usr/bin/sandbox-exec`); deterministic tests and the mock provider work
  without network, credentials, or local machine state.

## Project setup and build

From a fresh clone, configure repository-local Git hooks and Claude Code skill
symlinks, then run the complete verification suite:

```sh
make setup
make verify
```

`make setup` runs `make install-hooks`, `make install-skills`, and
`make verify-skills` in order and stops on the first failure. It does not
download dependencies, authenticate providers, modify global configuration, or
contact AI providers.

| Target                | Purpose                                            |
| --------------------- | -------------------------------------------------- |
| `make setup`          | Configure repository-local hooks and Claude skills |
| `make install-hooks`  | Install repository-local Git hooks                 |
| `make install-skills` | Install missing Claude skill symlinks              |
| `make verify-skills`  | Validate canonical skills and Claude symlinks      |
| `make verify`         | Run the complete verification suite                |

```sh
make help            # list targets
make build           # build orchestrator/bin/orchestrator and the shortener jar
```

Run orchestrator commands from the repository root; runtime state is written under
`var/` (gitignored) and is never committed.

## Configuring Claude Sonnet and Ollama DeepSeek

Models and binaries are configurable through environment variables (defaults shown):

| Variable                      | Default                          |
| ----------------------------- | -------------------------------- |
| `ORCHESTRATOR_PRIMARY_MODEL`  | `sonnet`                         |
| `ORCHESTRATOR_FALLBACK_MODEL` | `deepseek-v4.1-flash:1214-cloud` |
| `ORCHESTRATOR_CLAUDE_BIN`     | `claude`                         |
| `ORCHESTRATOR_OLLAMA_BIN`     | `ollama`                         |
| `ORCHESTRATOR_TASK_TIMEOUT`   | `15m`                            |
| `ORCHESTRATOR_MAX_TURNS`      | `50`                             |
| `ORCHESTRATOR_JAVA_HOME`      | auto-detected Java 21 home       |

- **Claude Sonnet (primary):** use the existing Claude Code subscription login
  (`claude` must be authenticated). No Anthropic API key is required or read.
- **Ollama DeepSeek (fallback):** use the existing Ollama authentication with
  `deepseek-v4.1-flash:1214-cloud` available. The orchestrator gives fallback
  subprocesses a temporary `HOME`/Claude configuration directory and does not
  modify global `~/.ollama` or Claude settings. Set the variables above to
  override the defaults before `preflight` or `run`.

Provider execution is one noninteractive Claude Code invocation per task:

- Primary: `claude --model <primary> -p --output-format json --json-schema <schema> --setting-sources project --strict-mcp-config --tools Read,Grep,Glob --permission-mode dontAsk --no-session-persistence --max-turns <n>` (mutating tasks use `--tools Read,Grep,Glob,Edit,Write` and `--permission-mode acceptEdits`; no shell tool and no MCP servers).
- Fallback: `ollama launch claude --model <fallback> --yes -- <same flags>` with a
  temporary `HOME`/Claude configuration directory; global `~/.ollama` and Claude
  settings are not modified.
- The Go orchestrator consumes strict structured JSON, never implements a custom
  LLM conversation loop or tool dispatcher, and sends an allowlisted environment
  with redacted outputs.

`orchestrator preflight` fails closed. It validates authentication and a
schema-valid reply, reported tools/MCP servers/plugins/hooks, a denied read canary
outside the workspace and denied write canary outside it, clean cancellation with
no surviving process-group members or later file changes, and the D8 sandbox
probes. Records are saved to `var/preflight.json`, keyed by profile, Claude Code
version, model, argument template, and sandbox profile digest. A missing or stale
primary record refuses real-provider runs with no override; a failed fallback
profile is recorded and disabled. Run preflight again after changing models, CLI
version, or sandbox policy.

```sh
./orchestrator/bin/orchestrator preflight
```

## Running the orchestrator

Build it with `make build`, then run the CLI from the repository root:

```text
orchestrator preflight
orchestrator run --request <text|@file> [--provider claude|mock] [--mock-script <file>] [--inject-fault <skill>:<attempt>:<timeout|invalid_output|verify_fail|out_of_scope|changes_required>]...
orchestrator resume <workflow-id>
orchestrator approve <workflow-id> --kind <design|plan|task|release> --revision <n> --subject-hash <hash> --token <token> [--task <key>] [--feedback <text>]
orchestrator reject <workflow-id> --kind <design|plan|task|release> --revision <n> --subject-hash <hash> --token <token> --feedback <text> [--task <key>]
orchestrator apply <workflow-id>
orchestrator status <workflow-id>
orchestrator metrics
```

- `run` creates a workflow under `var/workflows/<id>/` (atomic `state.json`,
  append-only `events.jsonl`, hashed artifacts, redacted provider outputs), copies
  non-ignored repository files to `var/workspaces/<id>`, warms per-workflow
  Gradle/Go caches unsandboxed from the unmodified workspace, then proves the
  Gradle wrapper and a sandboxed `make verify-module MODULE=shortener` succeed on
  the unmodified workspace before dispatching any provider task. Deterministic
  Gradle wrapper/lock/cache/daemon infrastructure failures are marked
  `infrastructure`, rolled back, and fail without retry or fallback. It then runs
  the seed lifecycle (`requirements`, optional brownfield `impact`, `architecture`,
  `planning`). The planning result is validated and human-approved before plan
  tasks execute.
- `--request @path` reads a Markdown/text requirement file.
- `--provider mock --mock-script <file>` runs a deterministic scripted provider
  (script format: `{"tasks": {"<key>": [{"result": {...}, "writes": {...}, "deletes": [...], "error": "timeout|unavailable|policy|invalid_output|provider"}]}, "skills": {...}}`). Mock runs are labeled `MOCK`.
- `--inject-fault <skill>:<attempt>:<fault>` is repeatable and matches the first
  task with that skill on the given primary attempt. Faults are labeled
  `CONTROLLED_FAULT`: `timeout` and `invalid_output` replace the provider reply;
  `verify_fail` writes an in-scope marker and fails verification; `out_of_scope`
  writes an out-of-scope file; `changes_required` returns a `CHANGES_REQUIRED`
  review result. Retry/fallback then runs the real provider.
- Human approvals (design, every plan revision, high-impact task diffs/artifacts,
  release) and blocking clarifications prompt on stdin and require a TTY. They are
  recorded with actor `human`, bound to the workflow id, plan revision, checkpoint
  kind, subject hash, and token; orchestrated worker agents have no approval
  channel. Without a TTY the workflow persists `awaiting_human`/`stopped`
  state and prints the exact `resume` command plus noninteractive `approve`/`reject`
  commands with the pending checkpoint token.
- `approve` / `reject` record an explicit operator decision noninteractively. The
  command must match the pending workflow id, checkpoint kind, plan revision, subject
  hash, and one-time approval token shown by `status` or the awaiting message (and
  `--task` when supplied); stale, duplicate, mismatched, or unauthorized attempts are
  rejected without changing state. The decision reuses the existing approval record
  and audit events, and does not advance the workflow by itself.
- Rejection with feedback reruns the producing task within its attempt budget;
  exhausted budgets fail the workflow. Approvals and clarifications from an older
  plan revision or subject are stale and rejected. `docs/ASSESSMENT.md` and other
  protected paths cannot be written by agents.
- `resume` continues a stopped or human-pending workflow. Without a TTY it consumes a
  recorded operator decision and continues until the next mandatory checkpoint; a
  TTY can still answer prompts directly. `SIGINT`/`SIGTERM` stops
  provider/verification process groups safely, restores in-flight mutating
  checkpoints, restores graceful-stop attempt budgets, records rollback/stopped
  events, and leaves state resumable.
- `apply` requires a completed workflow and a release approval matching the
  current cumulative diff hash and plan revision, refuses if the workspace is
  dirty or the source repository changed since start, applies the baseline-to-HEAD
  diff to the repository with `git apply`, never commits, and writes
  `var/workflows/<id>/applied.json`.
- `metrics` prints event-derived reliability metrics as JSON: workflow/task success
  rates, retry/fallback/rollback frequency, MTTR (recovery-start to matching
  recovery-complete; unrecovered counted separately), end-to-end latency, and
  counts separated by `REAL_PROVIDER`, `MOCK`, and `CONTROLLED_FAULT`.

The standalone orchestrator documentation, including the full CLI, provider
contract, mock-script example, security boundaries, and Detent extraction notes,
is [orchestrator/README.md](orchestrator/README.md).

## Running the shortener

```sh
./gradlew :shortener:bootRun     # port 8082; or make run MODULE=shortener
./gradlew :shortener:test        # JUnit 5
```

The shortener API contract is in `shortener/openapi.yaml`; usage details are in
`shortener/README.md`. The store path is configurable via application properties
and defaults under gitignored `var/`.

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

## Executing the three scenarios

All three scenarios are executable workflow inputs under `scenarios/`, not
planning documents. Each real-provider run requires the operator to answer
approval/clarification prompts in a terminal or to issue an explicit
approval/rejection that the supervising agent submits with the pending checkpoint
token; the agent never fabricates a decision. If a run is started without a TTY
it stops safely and prints the exact `orchestrator resume <workflow-id>` and
`approve`/`reject` commands.

```sh
make build
./orchestrator/bin/orchestrator preflight
```

### Scenario A — Greenfield

Request: [scenarios/greenfield.md](scenarios/greenfield.md)

```sh
./orchestrator/bin/orchestrator run --request @scenarios/greenfield.md
# Approve the architecture design, the validated plan, and the release readiness
# (and any high-impact task prompts) when prompted in the terminal.
# If the run stopped without a TTY:
./orchestrator/bin/orchestrator resume <workflow-id>
./orchestrator/bin/orchestrator apply <workflow-id>
make verify
```

This builds the shortener core (create, redirect, stats, JSON persistence,
validation, collision handling, tests, OpenAPI/usage docs) through real Claude
Sonnet execution with two parallel read-only reviews joined by release. Apply the
reviewed cumulative diff before starting Scenario B.

### Scenario B — Brownfield

Request: [scenarios/brownfield.md](scenarios/brownfield.md). Run from the verified
Scenario A implementation baseline.

```sh
./orchestrator/bin/orchestrator run --request @scenarios/brownfield.md \
  --inject-fault implementation:1:verify_fail \
  --inject-fault documentation:1:timeout \
  --inject-fault documentation:2:timeout \
  --inject-fault documentation:3:timeout \
  --inject-fault review:1:changes_required
# Approve design/plan/release prompts (and the replanned task graph) in the terminal.
./orchestrator/bin/orchestrator resume <workflow-id>   # only if the run paused
./orchestrator/bin/orchestrator apply <workflow-id>
make verify
```

This performs impact analysis, fixes the recorded/seeded defect, adds optional
validated aliases with `409` conflicts, updates tests and API/usage docs, and
demonstrates controlled verification-failure retry/rollback, exhausted-primary
fallback to Ollama DeepSeek (documentation task), and review-driven replanning.
All controlled attempts are labeled `CONTROLLED_FAULT`; the retried/fallback
attempts run the real provider and are labeled `REAL_PROVIDER`.

A separate labeled fault run can start from the same verified baseline, inject an
out-of-scope edit, and is expected to fail after policy rollback without changing
the repository (the recorded assessment evidence instead exercises policy rollback
through deterministic tests and the controlled `verify_fail` path):

```sh
./orchestrator/bin/orchestrator run --request @scenarios/brownfield.md \
  --inject-fault implementation:1:out_of_scope
./orchestrator/bin/orchestrator status <fault-workflow-id>   # status=failed
```

### Scenario C — Ambiguous requirements

Request: [scenarios/ambiguous.md](scenarios/ambiguous.md). Run from the verified
Scenario B implementation baseline.

```sh
./orchestrator/bin/orchestrator run --request @scenarios/ambiguous.md
# The requirements task raises blocking open_questions; in a terminal the operator
# answers the clarification prompt. If the run paused without a TTY:
./orchestrator/bin/orchestrator resume <workflow-id>
# Safe stop/resume demonstration: press Ctrl-C during a provider task (or send
# SIGINT/SIGTERM), then resume; the workflow restores checkpoints and budgets.
./orchestrator/bin/orchestrator resume <workflow-id>
./orchestrator/bin/orchestrator apply <workflow-id>
make verify
```

The orchestrator does not invent the expiration policy: it blocks downstream design
and implementation until the operator answers the clarification questions, records
the answers in state/events, reruns the requirements task with the answers before
design, and supports safe stop/resume with persistent state and preserved budgets.

## Human approvals and clarifications

- **Interactive path:** start a paused workflow with
  `./orchestrator/bin/orchestrator resume <workflow-id>` in a terminal. The prompt
  shows the subject hash, plan revision, summary, and diff (staged diff for
  high-impact tasks, cumulative diff for release). Type `yes` to approve, or enter
  rejection feedback to reject.
- **Noninteractive path:** read the pending checkpoint from
  `./orchestrator/bin/orchestrator status <workflow-id>` (or from the awaiting
  message printed by `run`/`resume`), then after the owner explicitly issues the
  decision run:

    ```sh
    ./orchestrator/bin/orchestrator approve <workflow-id> \
      --kind <design|plan|task|release> --revision <n> --subject-hash <hash> \
      --token <approval-token> [--task <key>] [--feedback <text>]
    ./orchestrator/bin/orchestrator reject <workflow-id> \
      --kind <design|plan|task|release> --revision <n> --subject-hash <hash> \
      --token <approval-token> --feedback <text> [--task <key>]
    ```

    The decision binds to the workflow id, checkpoint kind, plan revision, subject
    hash, and one-time token. Duplicate, stale, mismatched, and unauthorized attempts
    are rejected without state changes. Then continue noninteractively with
    `./orchestrator/bin/orchestrator resume <workflow-id>`; it consumes the recorded
    decision and runs until the next mandatory checkpoint. The pending token is
    minted with `crypto/rand` when the checkpoint is created, stays in engine state
    outside the workspace, and is never sent to worker agents; workers have no shell
    or approval channel, so they cannot approve their own work.

- **Clarification prompts** show each question and read a non-empty answer line per
  question in a terminal. Answers are recorded in `state.json` and `events.jsonl`.
- Inspect persisted state: `./orchestrator/bin/orchestrator status <workflow-id>`.
- Stop safely: `Ctrl-C` (SIGINT) or SIGTERM. Resume with `resume <workflow-id>`.
- Apply only after completion and approval: `./orchestrator/bin/orchestrator apply <workflow-id>`.
- View reliability metrics: `./orchestrator/bin/orchestrator metrics`.

## Verification

```sh
make verify                                   # skill checks, setup tests, and Go/Java gates
make verify-module MODULE=orchestrator        # gofmt, go vet, go test -race, coverage, build
make verify-module MODULE=shortener           # Gradle build: tests, Spotless, SpotBugs, JaCoCo
make verify-skills                            # read-only canonical skill and symlink validation
make test-scripts                             # tests for repository setup scripts
make test                                     # tests only
make format                                   # go fmt + Spotless apply
make smoke                                    # opt-in RUN_PROVIDER_SMOKE=1 read-only provider smoke
cd orchestrator && RUN_SANDBOX_VERIFY=1 go test ./internal/workspace -run TestSandboxBaselineVerify -v
```

`make verify` must pass before delivery. Real-provider smoke tests are opt-in,
read-only, and cover both profiles. The sandbox integration test is opt-in,
macOS-only, and runs unsandboxed warm-up plus sandboxed `make verify-module
MODULE=shortener` and `make verify` against an isolated copy of the repository.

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
- **Write scopes:** workflows may change the shortener's sources, tests, and API docs,
  plus `README.md` and the PRD, plan, and decisions. Build files, `orchestrator/`,
  scenarios, and submission evidence are protected, so a change that needs a new
  dependency requires a separate maintainer pull request first.

This configuration has been verified on macOS only.

## Final assessment report and evidence

- [docs/ASSESSMENT.md](docs/ASSESSMENT.md): the single final assessment report with
  actual requirements traceability, scenario results, approvals and clarification
  decisions, parallel execution timestamps, failure/retry/fallback/rollback and
  replanning analysis, safe stop/resume, reliability metrics, root-cause analysis,
  EGM review dispositions, verification/test results, risks, limitations, and
  reproduction steps.
- [docs/evidence/plans.md](docs/evidence/plans.md): sanitized generated task plans
  and dependency graphs from the three applied workflows.
- [docs/evidence/execution-records.json](docs/evidence/execution-records.json):
  sanitized workflow/task specifications, approvals, clarifications, applied
  records, events, and metrics for independent review from a fresh checkout.
- [orchestrator/README.md](orchestrator/README.md): standalone orchestrator/Detent
  overview, architecture, CLI, configuration, provider integration, security, and
  metrics.
- [docs/PRD.md](docs/PRD.md): requirements, architecture, scenarios, scope, risks.
- [docs/PLAN.md](docs/PLAN.md): implementation tasks, contracts, verification,
  traceability.
- [docs/DECISIONS.md](docs/DECISIONS.md): architectural and policy decisions.
- [shortener/README.md](shortener/README.md) and
  [shortener/openapi.yaml](shortener/openapi.yaml): shortener usage and API contract.
- [AGENTS.md](AGENTS.md): authoritative instructions for coding agents
  (`CLAUDE.md` imports it).

## Known limitations

- Provider execution depends on local Claude/Ollama authentication, quota, network,
  and model behavior; real runs are nondeterministic. Deterministic tests use the
  mock provider or scripted fakes and the mock/controlled origin labels stay
  separate in metrics.
- The shortener's JSON store is forward-only after expiration fields are written
  (older builds that reject unknown fields fail to start on upgraded files);
  expired links and their historical analytics are retained permanently, so the
  store grows and expired codes/aliases remain reserved. Expiry uses the wall
  clock, there is no authentication, rate limiting, or request-body size limit,
  and aliases are anonymous first-come-first-served names.
- Local single-writer state: one orchestrator process per workflow, no distributed
  locking or multi-host coordination; JSON/JSONL state and hashes provide local
  audit/traceability, not WORM storage, RBAC, or distributed immutability.
- The workspace copy protects the main tree, but a filesystem copy is not an OS
  security boundary. Agent file access relies on Claude Code tool permissions
  proven by preflight; verification uses macOS `sandbox-exec`, which Apple
  deprecates. The profile allows by default with targeted denials: external
  network is denied except loopback (the local Ollama port is denied), keychain
  and Apple event access are denied, writes are confined to workspace/cache/temp,
  reads under `/Users` and `/Volumes` are denied except workspace/cache, and the
  JVM attach/socket files needed by Mockito are allowed; `file-read-metadata` is
  allowed on literal ancestor directories of the workspace/cache/temp roots so
  JVM classpath canonicalization works when `var/` is under `/Users`. System files
  and shared temporary directories remain readable, loopback services other than
  the Ollama port remain reachable, and the workflow cache is writable by
  generated code.
  Writes to ignored paths do not appear in the diff. After `apply`, reviewed code
  runs unsandboxed like any other repository code.
- The orchestrator never runs a custom LLM conversation/tool loop; tasks are
  fresh-context one-shot Claude Code invocations. Same-context review is never
  labeled independent. EGM or another external reviewer is optional, read-only,
  and not a runtime dependency or approval authority.
- Prompts include bounded artifacts/diff context (with explicit truncation
  notices); large changes may require targeted workspace reads by the agent.
- TTY prompts and clarification checkpoints require a terminal. Non-TTY runs persist
  `awaiting_human`/`stopped` state and print the exact `resume` and noninteractive
  `approve`/`reject` commands with the pending checkpoint token; a recorded decision
  can then be consumed by `resume` without a terminal until the next checkpoint.
- A workspace `git apply` applies the baseline-to-HEAD diff to the repository
  working tree and never commits; the human owner remains responsible for final
  review, commits, and pushing. Uncommitted source changes before workflow start
  are preserved by `apply` only when the diff applies cleanly and the source
  fingerprint is unchanged.
