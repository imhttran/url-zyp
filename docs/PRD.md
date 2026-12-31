# PRD: Lightweight Agentic Software Engineering Orchestrator

> **Historical (D14, 2026-12-31):** the embedded orchestrator described here was retired from `main`; its source is preserved at tag [`submission-v1`](https://github.com/imhttran/url-zyp/tree/submission-v1). The orchestrator sections are kept as a record, and [§3.5](#35-shortener-scope-verified-behavior) is the current shortener scope; the shortener data limitations in §4 also still apply. See [D14](DECISIONS.md#d14-retire-the-embedded-orchestrator).

- Status: **implementation complete; scenarios demonstrated and verified** (see [ASSESSMENT](ASSESSMENT.md))
- Scope: requirements and architecture derived directly from the original assessment brief. Implementation follows [PLAN](PLAN.md) after planning approval.
- Related: [PLAN](PLAN.md) (tasks, verification, traceability), [DECISIONS](DECISIONS.md) (decisions), [README](../README.md) (setup/commands), [AGENTS](../AGENTS.md) (agent rules).

## 1. Objective and Assessment Context

Build a working prototype that transforms an engineering requirement into a reviewable engineering outcome using an agentic execution model. The prototype must demonstrate requirement understanding, task decomposition, multi-step execution, output generation, and validation across the SDLC with controlled autonomy.

The target application is a URL shortener built from scratch with core APIs, analytics, and reliability features, completed and improved with AI assistance while demonstrating engineering judgment. The scope covers greenfield work, brownfield enhancements/refactors/fixes, testing and documentation improvements, and both well-defined and ambiguous requirements. Agents execute under defined autonomy boundaries; humans own oversight, approvals, and final quality.

## 2. Requirements

### 2.1 Core Requirements

| ID  | Assessment requirement                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   | Planned demonstration                                                                                                                                                                                                                                                                                          |
| --- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A1  | **Requirement understanding** — interpret intent, identify ambiguity, normalize into a clear engineering problem.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        | Requirements stage produces normalized requirements, assumptions, acceptance criteria, and explicit `open_questions`; unresolved ambiguity blocks downstream work until a human clarification is recorded.                                                                                                     |
| A2  | **Task decomposition** — turn requirements into actionable tasks with dependencies and sequencing.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       | Planning stage produces tasks with stable keys, objectives, dependencies, write scopes, retry budgets, and high-impact flags; the engine derives verification commands from write scope and validates the dependency graph (unknown dependencies, cycles, invalid skills/scopes rejected).                     |
| A3  | **Codebase reasoning (brownfield)** — identify impacted modules/services/APIs/data flows and architectural understanding.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                | Brownfield scenario runs codebase/impact analysis over the existing repository before design; impact and design artifacts are passed downstream.                                                                                                                                                               |
| A4  | **Workflow orchestration (critical differentiator)** — non-linear, stateful SDLC orchestration with governance across requirements, architecture/design, implementation, testing, documentation, and release readiness: explicit dependency graph, entry/exit gates, sequential and bounded parallel paths with synchronization, cross-stage context and decision lineage, human approval checkpoints for high-impact actions, bounded retries, fallback, rollback, safe-stop, policy guardrails for security/compliance/change control, audit-grade observability/traceability, reliability metrics (success rate, retry/rollback frequency, MTTR, end-to-end latency), and controlled dynamic replanning when upstream outputs change. | Single workflow engine owns the task graph, lifecycle state, gates, scheduling, context/artifacts, approvals/clarifications, retries/fallback/rollback, safe stop/resume, bounded replanning, policy enforcement, JSONL audit events, and event-derived metrics. No infrastructure beyond local files and Git. |
| A5  | **Engineering output generation** — production-quality code, API/schema definitions, unit/integration tests, and supporting documentation with clean design and maintainability.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         | Implementation/testing/documentation stages run in an isolated Git workspace; deterministic Makefile/Gradle/Go quality gates and review checks block completion on failures; outputs include API/schema definitions, tests, and docs.                                                                          |
| A6  | **Validation and risk control** — identify risks, trade-offs, and failure scenarios; define validation and safety guardrails.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | Deterministic verification commands, structured-result validation, policy checks (write scope, protected paths, secret-like content, read-only integrity, source-repo escape), review/release gates, and documented risks/limitations.                                                                         |
| A7  | **Controlled autonomy** — agents execute multi-step work; humans provide oversight, approvals, and final quality control.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                | Agents run bounded tasks with explicit permissions and budgets; human checkpoints gate high-impact actions, clarifications, and release readiness; agents cannot approve their own work; approvals bind to subject hash and plan revision.                                                                     |
| A8  | **Final engineering summary** — plan/rationale, artifacts, risks/trade-offs/validation, assumptions, and limitations.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    | Release-readiness artifact and `docs/ASSESSMENT.md`, written only from actual results after implementation and demonstrations are verified.                                                                                                                                                                    |

### 2.2 Deliverables

| ID  | Deliverable                                                                                                     | Location/evidence                                                                                                           |
| --- | --------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- |
| D1  | Working prototype runnable end to end                                                                           | `orchestrator` + `shortener`, built/tested/verified through the root Makefile; scenarios run after implementation approval. |
| D2  | Architecture overview (components, orchestration model, control flow, key decisions)                            | This document and [DECISIONS](DECISIONS.md).                                                                                |
| D3  | Three scenarios — greenfield, brownfield, ambiguous — each showing decomposition, orchestration, and validation | Scenario definitions below; actual runs and outputs collected after implementation.                                         |
| D4  | Setup instructions                                                                                              | [README](../README.md) and root Makefile targets.                                                                           |
| D5  | Testing approach, limitations, and trade-offs                                                                   | Verification plan in [PLAN](PLAN.md), risk section below, and final summary after verification.                             |

### 2.3 Constraints and Non-Goals

- `orchestrator`: Go standard library first, single executable; port 8081 only if an HTTP interface is explicitly required later. Planning target was approximately 1,500–2,500 production Go lines excluding tests; final production Go is ~7,763 lines excluding tests because mandatory governance/security/recovery/test-support behavior grew the engine (nonbinding target exceeded; recorded in DECISIONS D3).
- `shortener`: Java 21 / Spring Boot, existing Gradle Wrapper, JUnit 5, Spotless, SpotBugs, JaCoCo, port 8082. OWASP Dependency-Check remains deferred unless explicitly required.
- The two applications remain independently buildable with no compile-time dependency; the root Gradle project is shared Java configuration only.
- Provider execution (default): **Claude Code noninteractive one-shot execution (`-p`)** per approved task. The Go orchestrator delegates each approved task to Claude Code and consumes its structured JSON output; Claude Code natively performs reasoning, tool invocation, file editing, and multi-step execution. The orchestrator does not implement a custom LLM conversation loop, tool dispatcher, or coding-agent harness, and remains responsible for workflow dependencies, approvals, verification gates, bounded retries, provider fallback, persistence, recovery, and metrics. Primary: Claude Sonnet (`claude --model sonnet`, native subscription); fallback: Ollama DeepSeek (`ollama launch claude --model deepseek-v4.1-flash:1214-cloud`, existing Ollama authentication); deterministic mock provider for tests. Model names remain configurable. No Anthropic API key or Codex CLI is required. Global Claude/Ollama configuration is not modified.
- Zed is an interactive development environment, not an orchestration runtime dependency.
- Runtime state, workspaces, artifacts, and scenario results live under `var/` (gitignored) and are never committed.
- Avoid unless directly justified by the brief: database servers, message brokers, distributed scheduling, microservices, Kubernetes, web dashboards, enterprise RBAC/SSO, custom coding-agent harnesses, custom EGM runtimes, plugin frameworks, redundant API layers, separate services per workflow responsibility, speculative extensibility, production deployment infrastructure.

## 3. Architecture

### 3.1 System Context and Actors

Go controls the workflow. Claude Code performs the engineering. Humans retain authority.

| Who / what         | When                    | Responsibility                                                                                               |
| ------------------ | ----------------------- | ------------------------------------------------------------------------------------------------------------ |
| Implementing agent | Development             | Implements the assessment project.                                                                           |
| EGM                | Development             | Independent read-only planning and implementation reviews; never a runtime dependency or approval authority. |
| Go orchestrator    | Runtime                 | Workflow scheduling, governance, recovery, and verification.                                                 |
| Claude Code        | Runtime                 | Agentic task execution: one noninteractive `claude -p` per task.                                             |
| Claude Sonnet      | Runtime                 | Primary execution model.                                                                                     |
| Ollama DeepSeek    | Runtime                 | Fallback model for eligible provider failures only.                                                          |
| Lifecycle skills   | Runtime and development | Reusable engineering instructions.                                                                           |
| Git                | Runtime                 | Workspace isolation, checkpoints, and rollback.                                                              |
| JSON and JSONL     | Runtime                 | Persistent state, audit events, and the source of reliability metrics.                                       |
| Human operator     | Both                    | Clarification, high-impact approvals, and final ownership; agents cannot approve their own work.             |

The target application is `shortener` (Java 21 Spring Boot), edited only inside an isolated workspace.

```mermaid
flowchart LR
    H([Operator / approver])
    subgraph orch[orchestrator: one Go process]
        W[CLI and workflow engine<br/>dependencies, approvals, verification gates,<br/>retries/fallback, persistence, recovery, metrics]
        PR[provider delegation]
        WS[workspace]
        ST[state, events, metrics]
    end
    subgraph agents[Claude Code CLI one-shot -p: no shell, no MCP]
        C[Claude Sonnet primary<br/>claude --model sonnet]
        O[Ollama DeepSeek fallback<br/>deepseek-v4.1-flash:1214-cloud]
    end
    M[Scripted mock<br/>in-process, tests and dry runs]
    subgraph box[macOS sandbox]
        V[Gradle and Make verification]
    end
    R[(Repository)]
    COPY[(var/workspaces copy)]
    H <-->|terminal| W
    W -->|delegate approved task| PR
    PR -->|one-shot claude -p per task| agents
    PR -.->|mock provider| M
    agents -->|structured JSON result| W
    agents -->|Read, Grep, Glob, Edit, Write<br/>native reasoning and multi-step execution| COPY
    W --> WS --> COPY
    W --> V --> COPY
    W --> ST
    R -->|copy non-ignored files| WS
    WS -->|apply after release approval| R
```

### 3.2 Components

| Component (planned package)                                                   | Assessment purpose                                                                                                                                                                                                                                | Why necessary / why the simplest reliable option                                                                                                                                                                                                                                                                                                                                                                              | Requirements |
| ----------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------ |
| CLI and workflow engine (`cmd/orchestrator`, `internal/workflow`)             | Run/resume workflows; delegate approved tasks to Claude Code and consume structured JSON; own lifecycle graph, scheduling, gates, context/artifacts, approvals/clarifications, retries/fallback/rollback, safe stop, replanning, policy, metrics. | No local standard-library tool provides deterministic workflow governance, and an external workflow platform would add infrastructure outside scope. One cohesive in-process Go component with an explicit task graph, bounded goroutines, and engine-owned gates is the smallest reliable option; no custom LLM conversation loop, tool dispatcher, agent harness, workflow framework, HTTP service, or plugin system.       | A1–A8, D1    |
| Provider execution (`internal/provider`)                                      | Default execution mode: one-shot noninteractive Claude Code `-p` per approved task, returning structured JSON; support primary/fallback/mock and isolate provider environments.                                                                   | Claude Code CLI natively provides reasoning, tool invocation, file editing, multi-step execution, JSON output/schema validation, and sandbox controls; rebuilding a harness or tool dispatcher is unnecessary. One common `claude -p` invocation path with configurable model, allowlisted environment, timeouts, process-group cancellation, and redacted output is simplest; mock is deterministic only for tests/dry runs. | A4, A5, A7   |
| Local state, events, artifacts, and metrics (`internal/state`)                | Persist resumable state, artifacts, audit events; compute reliability metrics; support lineage and safe stop/resume.                                                                                                                              | Standard-library files are sufficient locally; no database or queue is needed. One workflow directory under `var/` with atomic `state.json`, append-only `events.jsonl`, and hashed artifacts; metrics derived from events instead of a separate reporting subsystem.                                                                                                                                                         | A4, A6, A8   |
| Human approval and clarification (in `internal/workflow`)                     | Enforce human oversight for high-impact actions and blocking ambiguities.                                                                                                                                                                         | No external approval service is needed for a local prototype. Terminal checkpoints or explicit operator `approve`/`reject` commands with persisted pending/approved/rejected and clarification records bound to workflow id, plan revision, checkpoint kind, subject hash, and a per-checkpoint operator token are the simplest reliable human boundary; orchestrated worker agents have no approval channel.                 | A1, A4, A7   |
| Workspace isolation and recovery (`internal/workspace`)                       | Keep agent edits away from the user's working tree; provide diffs, checkpoints, rollback, and recovery.                                                                                                                                           | Git already provides commits, diffs, reset, and history, but the assessment works with uncommitted user changes and needs isolation. Copy the working tree to `var/workspaces/<id>`, keep its Git directory outside it, commit per mutating task, roll back inside the copy, and apply the approved diff back with `git apply`. This is simpler than worktree registration/cleanup and supports uncommitted work.             | A4, A5, A6   |
| Lifecycle skills and structured results (`internal/skill`, `.agents/skills/`) | Provide shared stage instructions across providers and validate agent output.                                                                                                                                                                     | The project already uses Markdown skills with Claude symlinks; duplicating instructions per provider or building a skill language is unnecessary. Load/validate canonical `.agents/skills/<name>/SKILL.md`, inject skill + task context into prompts, and strictly validate structured JSON results.                                                                                                                          | A1–A5, A7    |
| Deterministic policy and verification gates (engine-owned)                    | Enforce write scope, protected paths, security/change control, read-only behavior, and deterministic verification.                                                                                                                                | Make/Gradle/Go tooling already validates code; Git already computes diffs; Claude Code provides tool/sandbox restrictions. Engine-owned checks (fixed Makefile commands, changed-file scope matching, protected paths, secret-like diff scan, source-repo fingerprint, checkpoint rollback) avoid a custom policy language or service.                                                                                        | A4, A6       |
| Shortener application (`shortener`)                                           | Target system under change; demonstrates engineering outputs and brownfield work.                                                                                                                                                                 | Spring Boot foundation and Gradle quality tooling already exist. Business functionality is deliberately absent until scenarios implement it after approval.                                                                                                                                                                                                                                                                   | A5, D1, D3   |

### 3.3 Orchestration Model and Control Flow

- **Lifecycle stages and skills:** `requirements` (understanding/ambiguity), `architecture` (design and brownfield impact), `planning` (task decomposition), `implementation` (code/tests), `testing` (deterministic validation), `documentation` (docs/API/schema), `review` (fresh-context review and findings), `release` (readiness, final summary, residual risks).
- **Provider delegation (default):** each approved task is delegated as a single noninteractive Claude Code one-shot invocation (`claude -p`) and the orchestrator consumes its structured JSON output. Claude Code owns native reasoning, tool invocation, file editing, and multi-step execution; the orchestrator owns workflow dependencies, approvals, verification gates, bounded retries, provider fallback, persistence, recovery, and metrics, and implements no custom LLM conversation loop, tool dispatcher, or coding-agent harness. Primary is Claude Sonnet (`claude --model sonnet`); fallback is Ollama DeepSeek (`ollama launch claude --model deepseek-v4.1-flash:1214-cloud`).
- **Graph and scheduling:** seed read-only tasks cover requirements, optional brownfield impact analysis, architecture, and planning. The planning result supplies implementation, testing, documentation, review, and release tasks with explicit dependencies. Only valid DAGs are accepted; independent read-only tasks may run in bounded parallel (maximum 2 concurrent tasks) and synchronize at declared joins; mutating tasks run exclusively to keep workspace changes serialized.
  **Workflow state machine** (tasks move `pending` → `running` → `done` or `failed`):

```mermaid
stateDiagram-v2
    [*] --> running: run (preflight passed)
    running --> awaiting_human: approval or clarification
    awaiting_human --> running: approved or answered
    awaiting_human --> running: rejected, budget remains
    awaiting_human --> failed: rejected, budget exhausted
    running --> running: retry, fallback, rollback, replan
    running --> stopped: SIGINT or SIGTERM
    awaiting_human --> stopped: SIGINT or SIGTERM
    stopped --> running: resume
    running --> failed: policy violation or exhausted limit
    running --> completed: release READY and approved
    completed --> [*]
    failed --> [*]
```

**Runtime SDLC workflow** (designed behavior; diamonds are gates; dotted edges are conditional or recovery paths). The implementation-to-review shape is what a valid plan is expected to produce; the engine schedules from the approved graph's dependencies.

```mermaid
flowchart TD
    IN([input requirement]) --> REQ[requirements analysis]
    IN -.->|brownfield| IMP[impact analysis]
    REQ --> Q{open questions?}
    Q -->|yes| HC{human: clarify}
    HC -.->|answer, max 2 rounds| REQ
    Q -->|no| ARCH[architecture and design]
    IMP --> ARCH
    ARCH --> G1{human: approve design}
    G1 -.->|rejected, budget remains| ARCH
    G1 --> PLAN[task decomposition]
    PLAN --> DAG{DAG valid?}
    DAG -.->|no, bounded retry| PLAN
    DAG --> G2{human: approve task graph}
    G2 -.->|rejected, budget remains| PLAN
    G2 --> SCH[dependency-aware scheduler<br/>writes exclusive, reads max 2 in parallel]
    SCH --> IMPL[implementation]
    IMPL --> V1{sandboxed verify}
    V1 --> TEST[testing]
    TEST --> V2{sandboxed verify}
    V2 --> DOC[documentation]
    DOC --> V3{sandboxed verify}
    V3 --> R1[review: correctness]
    V3 --> R2[review: security]
    R1 --> J{join}
    R2 --> J
    J --> V4{sandboxed make verify}
    V4 --> REL[release readiness]
    REL --> G3{human: approve cumulative diff}
    G3 -.->|rejected, budget remains| REL
    G3 --> APPLY[operator runs apply<br/>to the repository]
    APPLY --> OUT([verified engineering output])

    J -.->|CHANGES_REQUIRED, max 2 plan revisions| PLAN
    UP[upstream artifact changed] -.->|replan, then revalidate and reapprove| PLAN

    V1 & V2 & V3 & V4 -.->|fail| RB[rollback to checkpoint]
    RB -.->|budget remains: retry primary| SCH
    PF[eligible provider failure<br/>primary attempts exhausted] -.->|one fallback attempt,<br/>checkpoint restored| SCH
    RB -.->|budget exhausted| FAIL([failed])
    POL[policy or security violation] -.->|rollback, no fallback| FAIL
    SIG[SIGINT or SIGTERM] -.-> STOP[safe stop<br/>state persisted]
    STOP -.->|resume| SCH
```

Only dependency-ready tasks run. Mutating tasks never run concurrently with each other or with conflicting work. Any task may raise `open_questions`, not only requirements analysis.

**Provider execution** (one task attempt):

```mermaid
flowchart TD
    SCH[Go task scheduler] --> CTX[task spec, lifecycle skill, bounded context]
    CTX --> CC[Claude Code one-shot -p<br/>primary: Claude Sonnet]
    CC --> VAL{structured result valid?}
    VAL --> GATE{policy and verification gate}
    GATE -->|pass| ST[persist result, artifacts, audit events]
    ST --> NEXT[next eligible task]

    VAL -.->|invalid: retry primary within budget| CTX
    GATE -.->|verification fail: rollback,<br/>retry primary within budget| CTX
    CC -.->|timeout or unavailable| B{primary budget left?}
    B -.->|yes| CTX
    B -.->|no: one attempt| FB[fallback: Claude Code via Ollama<br/>deepseek-v4.1-flash:1214-cloud]
    FB -.-> VAL
    CC -.->|permission, authentication, or policy failure| STOP([fail, no fallback])
    GATE -.->|security or policy violation| STOP
```

The attempt, raw provider output, and audit events are also recorded as they happen. Fallback is sequential and conditional, never simultaneous with the primary. It is unavailable to a task that has already had a non-eligible failure, and a fallback profile that failed preflight is disabled. A rejected human approval or a security failure never triggers fallback. Tests replace the Claude Code step with the deterministic mock provider. Real execution also requires a current passing preflight ([DECISIONS](DECISIONS.md) D7).

**Implementation status (2026-12-21):** the `provider`, `state`, `workspace`, `skill`, and `workflow` packages and the CLI are implemented and verified end to end. Scenarios A (`20261221-042225-638d16a7`), B (`20261221-051336-75c09348`), and C (`20261221-064026-10d2f722`) completed with real providers, were approved, and were applied; final `make verify` passed. EGM implementation-review fixes (inline sandbox profile, explicit workspace Git paths, removal of unsandboxed resume warm-up, structured provider-error classification, non-recoverable policy failures, clarification budget/artifact fixes, terminal-only metric frequencies/recovery IDs) are included. Full evidence, failure analysis, and limitations are in [ASSESSMENT](ASSESSMENT.md).

- **Entry/exit gates:** entry requires completed dependencies, valid task spec, clean/checkpointed workspace, and no unresolved clarification/approval. A valid plan contains implementation, testing, documentation, review, and release tasks, and release depends on all others. Exit requires a valid structured result with the skill’s allowed status, read-only integrity (no file changes) or mutating policy compliance, and review/release status gates. For each mutating task the engine first checks the diff (write scope, protected paths, secret scan) so an edited build file never executes, then runs `./gradlew :shortener:spotlessApply`, rechecks the diff, runs `make verify-module MODULE=shortener`, and rechecks the diff and source fingerprint. Before the release task the engine runs `make verify` and puts the result and approval records in that task’s context.
- **Context and lineage:** each task receives the skill instructions, objective, original request, ancestor artifacts, recorded clarification answers, prior failure/review feedback, and bounded workspace context (tracked files, diff stat/log, and full diff for review/release). Artifacts are stored per workflow with task key, name, revision, path, and digest; replanning preserves prior revisions and increments plan revision.
- **Human checkpoints:** design/architecture, the validated task graph of every plan revision, and release readiness always require human approval; the release prompt shows the cumulative diff and binds to its hash, so nothing unreviewed reaches the repository. A task flagged `high_impact: true` also requires approval of its staged diff (mutating) or artifact (read-only). Rejection with feedback reruns the producing task within its attempt budget; an exhausted budget fails the workflow. A result with `open_questions` is `BLOCKED` until a human answers; the task then reruns with the answer without consuming an attempt (maximum 2 clarification rounds). Out-of-scope edits are policy violations (rollback and fail), never approval candidates. Approvals bind to the workflow id, plan revision, checkpoint kind, and subject hash; stale or rejected approvals block the action; worker agents cannot approve. TTY prompts remain available by default. An operator, or a supervising agent submitting only an explicit owner decision, may instead run `orchestrator approve|reject <workflow-id> --kind ... --revision ... --subject-hash ... --token ...` with the per-checkpoint token minted after the producing provider task exits and stored outside the workspace; duplicate, stale, mismatched, and unauthorized decisions are rejected, and `resume` consumes a recorded decision without a TTY until the next mandatory checkpoint. Port 8081 is not used.
- **Retries, fallback, rollback, safe stop, replanning:**
    - Retries are bounded per task and plan revision (default 2 attempts, maximum 3) with corrective feedback; deterministic verification or invalid-output failures retry the primary provider only within budget and never fall back. Provider policy/permission failures fail immediately.
    - Fallback applies only to eligible provider failures (e.g. timeout, service/quota unavailable) after the primary attempt budget is exhausted, with one bounded fallback attempt; it never bypasses approvals, policy, verification, or retry limits.
    - Mutating tasks restore their checkpoint before retry/fallback and on policy/verification/approval failures; rollbacks are recorded.
    - Signals (SIGINT/SIGTERM) safely stop provider process groups, restore the last checkpoint for any in-flight mutating task so partial edits never survive resume, persist non-terminal tasks as pending with graceful-stop attempts restored, record rollback/recovery events, and allow CLI resume. Hard crashes conservatively retain in-flight attempt counts, and resume restores any dirty workspace to its last checkpoint before continuing.
    - Review `CHANGES_REQUIRED`, or a rerun upstream task (requirements/architecture) producing a different artifact digest, triggers bounded replanning (maximum 2 plan revisions per workflow): rerun planning, validate and approve the new graph, rerun every task in it (workspace changes stay; no matching of old to new tasks), with a clarification raised during implementation or review rerunning requirements as the upstream case, inject feedback, preserve artifact history, invalidate prior approvals, and fail safely at the limit.
- **Policy and audit:** provider subprocesses get an allowlisted environment, no secrets, redacted output, and no global configuration changes. Agents get no shell and no MCP servers: read-only tasks have Read/Grep/Glob, mutating tasks add Edit/Write (exact flags in [DECISIONS](DECISIONS.md) D7). Verification runs agent-written code before a human has read it, so every command that builds or runs workspace code, including formatting and `make verify`, runs inside the OS sandbox of [DECISIONS](DECISIONS.md) D8 with a cleared environment, no Gradle daemon, a timeout, and process-group kill. If the sandbox is unavailable or fails preflight, nothing runs. Initial protected path set: `.git/**`, `.github/**`, `.githooks/**`, `.agents/**`, `.claude/**`, `gradle/**`, `gradlew*`, `settings.gradle`, `build.gradle`, `shortener/build.gradle`, `go.mod`, `orchestrator/**`, `scripts/**`, `config/**`, `var/**`, `Makefile`, `AGENTS.md`, `CLAUDE.md`, `.gitignore`, `.editorconfig`, `.gitattributes`, `.java-version`, and `docs/ASSESSMENT.md`. Workspace isolation is not an OS security boundary; engine policy checks and rollback provide defense in depth. JSONL events record workflow/task/attempt lifecycle, provider origin/model/duration, verification, policy, rollbacks, approvals/clarifications, replans, recoveries, and completion/failure.
- **Metrics:** computed from recorded events — success rate; retry and rollback frequency; MTTR from failure recovery start to recovery completion; end-to-end latency; origin counts separating `REAL_PROVIDER`, `MOCK`, and `CONTROLLED_FAULT` (exact definitions in [PLAN](PLAN.md)).

### 3.4 Scenarios

Scenarios run in order in isolated Git workspaces; after release approval the operator applies each result to the repository before the next starts. Mock/controlled runs are labeled and never presented as real agent execution. Completed applied workflows: A `20261221-042225-638d16a7`, B `20261221-051336-75c09348`, C `20261221-064026-10d2f722`; all other workflow records are preserved as failed or superseded evidence.

- **Greenfield:** build the shortener core (§3.5) from the minimal Spring Boot foundation through the full lifecycle, with two parallel read-only reviews (correctness, security) joined at release.
- **Brownfield:** analyze the applied shortener in parallel with requirements, fix one defect recorded by greenfield review (or a seeded one, labeled as seeded), improve the related tests, and add custom aliases (optional `alias`, `[A-Za-z0-9_-]{3,32}`, `409` if taken; first to cut); demonstrate impact analysis, approvals, injected retry/fallback/rollback and review-driven replanning. A separate labeled out-of-scope fault run is an optional demonstration (covered by deterministic policy tests; not executed as a separate applied workflow in this assessment).
- **Ambiguous:** start with an intentionally ambiguous requirement (“make links expire appropriately”), demonstrate a blocking clarification checkpoint, incorporate the human answer, implement/verify the clarified behavior, and demonstrate safe stop/resume. Final behavior: service-wide `shortener.link-ttl`, fixed creation-time `expiresAt`, `410 Gone` expired redirects, `200` historical stats, legacy non-expiring records, retained/reserved expiry.

```mermaid
flowchart LR
    F[clean Spring Boot<br/>foundation] -->|greenfield| S[working URL shortener]
    S -->|brownfield| E[verified enhancement]
    E -->|ambiguous| C[clarified, approved,<br/>verified enhancement]
```

| Capability                                    | Greenfield |           Brownfield           |           Ambiguous            |
| --------------------------------------------- | :--------: | :----------------------------: | :----------------------------: |
| Full lifecycle, human approvals, verification |    yes     |              yes               |              yes               |
| Parallel paths and join                       |  reviews   | impact + requirements, reviews | requirements + impact, reviews |
| Codebase impact analysis                      |            |              yes               |              yes               |
| Retry, fallback, rollback, replanning         |  recovery  |       injected, labeled        |         real fallback          |
| Blocking clarification                        |            |                                |              yes               |
| Safe stop and resume                          |            |                                |              yes               |

This is the validated scenario coverage. Actual results and residual limitations are recorded in [ASSESSMENT](ASSESSMENT.md).

### 3.5 Shortener Scope (verified behavior)

| Endpoint                           | Success                                                                           | Errors                                                                          |
| ---------------------------------- | --------------------------------------------------------------------------------- | ------------------------------------------------------------------------------- |
| `POST /api/links` `{url[, alias]}` | `201` `{code, shortUrl, url, expiresAt}`; optional alias `[A-Za-z0-9_-]{3,32}`    | `400` invalid URL/alias (including reserved `error`); `409` alias/code conflict |
| `GET /{code}`                      | `302` to URL, click recorded; `Location` preserves stored URL bytes               | `410 Gone` expired (no `Location`, click, or write); `404` unknown              |
| `HEAD /{code}`                     | `302` no click                                                                    | `410 Gone` expired; `404` unknown                                               |
| `GET /api/links/{code}/stats`      | `200` stored link fields including nullable `expiresAt` (including expired links) | `404` unknown                                                                   |

- **Expiration:** service-wide Spring property `shortener.link-ttl`, default `30d`, inclusive range `1m`–`365d`, invalid configuration fails startup; fixed `expiresAt = createdAt + TTL` persisted at creation; legacy records with missing/null `expiresAt` never expire; expired records/analytics retained and codes/aliases permanently reserved (no cleanup).
- **Persistence:** one JSON file (Jackson strict loader), atomic temp-file-and-move writes, survives restart; path configurable, default under gitignored `var/`; forward-only store format once `expiresAt` is written; corrupt data fails startup without overwrite; injectable `Clock` for deterministic tests.
- **Reliability:** no lost clicks or duplicate codes under concurrent requests; code collisions retried; expired access never writes.
- **API definition:** `shortener/openapi.yaml`; usage details in `shortener/README.md`.
- **Errors:** malformed JSON `400`; failed store write `500`, never silently lost link/click.
- **Exclusions:** no new dependencies (validation manual), authentication, rate limiting, body-size limit, cleanup scheduler, per-link TTL, or unlimited mode.

## 4. Risks, Assumptions, and Limitations

- **Provider nondeterminism and availability:** real Claude/Ollama execution depends on local CLI authentication/quota/network and is nondeterministic. Deterministic mock tests remain the default gates; real-provider smoke tests are opt-in, read-only, and failures are reported as blockers.
- **Local single-writer persistence:** one engine process per workflow; no distributed locking/multi-host coordination; guarantees are local audit/traceability, not WORM/RBAC.
- **Boundaries are local, not airtight:** the workspace copy only protects the main tree. Agent file confinement relies on Claude Code permissions proven by preflight, not on an OS sandbox. The verification sandbox relies on macOS `sandbox-exec` (deprecated by Apple) and allows by default with targeted denials: system files and temporary directories stay readable, other loopback services stay reachable, and not every macOS service is blocked. The profile is passed inline to `sandbox-exec -p`, `.git` writes are denied, and engine Git uses explicit workspace Git directories; resume never runs unsandboxed warm-up. Real runs are macOS only. Writes to ignored paths do not appear in the diff. Noninteractive operator decisions rely on that same confinement, the absence of a shell tool for workers, and a per-checkpoint token generated after the producing provider task exits; if confinement cannot be proven, the TTY prompt remains the only approval path.
- **Shortener data limitations:** forward-only store compatibility after `expiresAt` writes; expired records and aliases are retained permanently (store grows); expiry uses the wall clock; no authentication, rate limiting, request-body limit, or alias ownership; alias names can be squatted.
- **Schedule:** 24 focused hours over three days is a target with a small buffer, not a measured estimate; see [PLAN](PLAN.md) §2.
- **Context size:** prompts include bounded artifact/diff context; large changes may be truncated with a notice, so agents may need targeted file reads in the workspace.
- **Review independence:** provider tasks run in fresh contexts; EGM remains optional/external and is not a runtime dependency. Provenance is reported honestly.
- **Scope discipline:** optional infrastructure and conveniences are excluded to keep the prototype testable and deliverable within the assessment scope.
- **Assumptions:** local toolchains are available (Go matching `orchestrator/go.mod`, Java 21, Gradle Wrapper, Make, Git); existing Claude subscription and Ollama authentication are available for optional real-provider runs; the original assessment brief is preserved outside the repository.
