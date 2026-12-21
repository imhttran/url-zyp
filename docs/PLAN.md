# Plan: Implementation, Verification, and Assessment Traceability

- Status: **Planning approved — implementation not started**
- No business implementation is performed in this phase. Implementation tasks below start only after explicit human approval at the checkpoint in Section 7.
- Related: [PRD](PRD.md), [DECISIONS](DECISIONS.md), [README](../README.md), [AGENTS](../AGENTS.md).

## 1. Current Baseline (Cleanup Completed)

- Authorized cleanup removed previous Go orchestration business code, Java shortener business logic/endpoints/business tests, obsolete provider scripts/configuration, superseded documents under `docs/`, and generated runtime/worktree/build artifacts.
- Retained minimal foundations: `orchestrator/go.mod` + minimal Go entry point; minimal Spring Boot application (port 8082) + context test; Gradle Wrapper and Java quality tooling; root Makefile, Git hooks, CI; `CLAUDE.md` (`@AGENTS.md`); canonical lifecycle skills and Claude symlinks.
- Foundation verification (2026-12-20): `make verify` exit 0. Go format, vet, race test, coverage, and build pass with no Go tests yet (0.0% coverage); Java build, Spotless, SpotBugs, JaCoCo, and 1 context test pass. The run exposed a Makefile defect (`go build ./...` left an unignored binary in `orchestrator/`), fixed with `-o /dev/null` and re-verified.
- Remaining source: a 10-line Go `main` that prints a notice, the Spring Boot application class, its context test, and `server.port`. No orchestrator or shortener business logic remains.
- Skill readiness: eight canonical `.agents/skills/<name>/SKILL.md` files have valid frontmatter/names/bodies; `.claude/skills/<name>` relative symlinks resolve to the canonical files. EGM is an external optional reviewer, not a project skill or runtime dependency.
- Documentation baseline: only `docs/PRD.md`, `docs/PLAN.md`, and `docs/DECISIONS.md` exist under `docs/`; `docs/ASSESSMENT.md` is intentionally not created until final implementation and demonstration verification.
- The reset, foundation, tooling, skills, and planning documents are committed together as `planning`; earlier history is preserved.

## 2. Implementation Tasks (Blocked Until Approval)

Target: 24 focused hours over three days. Hours are a planning budget, not a measurement. Rows are in execution order.

| ID  | Task and acceptance                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | Depends on | Hours | Total |
| --- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------- | ----- | ----- |
| T0  | **Open the phase.** The implementing agent updates the phase wording listed in `AGENTS.md` §1.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                 | Approval   | 0.5   | 0.5   |
| T2  | **Provider and preflight** (`internal/provider`). Default provider execution: one-shot noninteractive Claude Code `-p` per approved task; Go delegates the task and consumes structured JSON, with no custom LLM conversation loop, tool dispatcher, or coding-agent harness. Primary Claude Sonnet (`claude --model sonnet`); fallback Ollama DeepSeek (`deepseek-v4.1-flash:1214-cloud`); scripted mock; preflight (D7). Fake-CLI tests: success, nonzero exit, timeout, cancel, invalid JSON, unknown field, injected fault; preflight fails closed. Real preflight passes. | T0         | 3.5   | 4     |
| T4  | **Workspace, sandbox, apply** (`internal/workspace`). D6 and D8. Tests: main tree untouched until `apply`; ignored files not copied; modes and symlinks kept; rollback restores; sandbox probes denied; `apply` refused without release approval or after a source change.                                                                                                                                                                                                                                                                                                     | T2         | 3     | 7     |
| T1  | **CLI, state, events, metrics** (`cmd/orchestrator`, `internal/state`). Tests: atomic `state.json`; monotonic event sequence; artifact path escape rejected; §5 metrics from a fixed event file.                                                                                                                                                                                                                                                                                                                                                                               | T0         | 1.5   | 8.5   |
| T3  | **Skills and results** (`internal/skill`). Tests: missing or invalid skill, unknown field, trailing data, prohibited status, truncation notice.                                                                                                                                                                                                                                                                                                                                                                                                                                | T1         | 1     | 9.5   |
| S   | **First working workflow.** Sequential requirements → design approval → implementation of PRD §3.5 → sandboxed verify → diff approval → apply, on the real primary provider from a throwaway copy of the repository. Acceptance: a shortener that passes `make verify` and serves all three endpoints.                                                                                                                                                                                                                                                                         | T1–T4      | 2.5   | 12    |
| T5  | **Engine** (`internal/workflow`). Graph validation, bounded parallel reads with join, gates, approvals, clarifications, lineage. Tests: cycle and unknown reference rejected; reads overlap and join; writes exclusive; stale, rejected, and non-TTY approvals block.                                                                                                                                                                                                                                                                                                          | S          | 3     | 15    |
| T6  | **Recovery.** Retry, fallback, rollback, safe stop/resume, replanning. Tests: budgets; fallback eligibility; checkpoint restore; protected-path and secret rejection; SIGINT leaves no partial edit; replan limit.                                                                                                                                                                                                                                                                                                                                                             | T5         | 3     | 18    |
| T7a | **Greenfield** with the full engine, then apply (§3 A).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        | T6         | 1     | 19    |
| T7b | **Brownfield**: bug fix, tests, alias, fault runs (§3 B).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      | T7a        | 1.5   | 20.5  |
| T7c | **Ambiguous**: clarification and stop/resume (§3 C).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           | T7b        | 0.5   | 21    |
| T8  | **Final verification and report.** Independent EGM review of the implementation diff (D10) and fixes; then `make verify`; fresh-checkout setup check including a mock scenario command; `docs/ASSESSMENT.md` from actual results with task graphs, key events, and metrics.                                                                                                                                                                                                                                                                                                                                                                            | T7c        | 1.5   | 22.5  |

Contingency: 1.5 hours.

- **Early result:** S yields a functional shortener at about hour 12. If T5–T7a overrun, the S result can be applied so a working product exists, labeled as produced by the thin workflow.
- **Schedule pressure never removes a mandatory requirement.** The schedule extends, or the item is reported as not done. Functionality written or fixed outside the orchestrator, including by the implementing agent, is labeled `MANUAL` in `docs/ASSESSMENT.md` and never presented as agent-executed.
- **Schedule risks:** preflight failing for either profile (D7 then needs redesign); provider quota, latency, or malformed structured output; agent-written Java failing SpotBugs within 2–3 attempts; safe stop and replanning taking longer than 3 hours; the sandbox needing further allowances once the shortener has real tests; Gradle cache warm-up needing network.
- **Removable without losing a mandatory requirement,** in this order: the `status` command; alias enhancement (brownfield keeps the bug fix and tests); real-provider fault runs (use mock, labeled); live fallback inside scenarios (keep tests and preflight); real-provider run of the ambiguous scenario (use mock, labeled).
- **Not removable:** explicit DAG, parallel paths and join, human approvals, retries, fallback, rollback, safe stop, replanning, policy checks, audit events, the four metrics, three scenarios, and the deliverables.

### 2.1 Contracts

- **CLI:** `orchestrator preflight`, `run --request <text|@file> [--provider claude|mock] [--mock-script <file>] [--inject-fault <skill>:<attempt>:<timeout|invalid_output|verify_fail|out_of_scope|changes_required>]...` (repeatable; matches the first task with that skill), `resume <id>`, `apply <id>`, `status <id>`, `metrics`. Approvals and clarifications are prompts inside `run`/`resume`. Injected faults are recorded as `CONTROLLED_FAULT`.
- **Provider delegation (default):** each approved task is delegated as one noninteractive Claude Code one-shot invocation (`claude -p`, primary Claude Sonnet or fallback Ollama DeepSeek `deepseek-v4.1-flash:1214-cloud`) and the Go orchestrator consumes its structured JSON output. Claude Code owns native reasoning, tool invocation, file editing, and multi-step execution; the orchestrator owns workflow dependencies, approvals, verification gates, bounded retries, provider fallback, persistence, recovery, and metrics, with no custom LLM conversation loop, tool dispatcher, or coding-agent harness.
- **State (`state.json`):** `id`, `request`, `status` (`running|awaiting_human|stopped|failed|completed`), `plan_revision`, `source_fingerprint`, `tasks[]` (spec, status, attempts), `approvals[]` (subject hash, revision, decision, feedback), `clarifications[]`.
- **Events:** `seq`, `time`, `actor`, `workflow`, `task`, `attempt`, `type`, `outcome`, `origin`, `detail`. Types: `workflow_started|completed|failed|stopped`, `task_started|completed|failed`, `retry`, `fallback`, `rollback`, `recovery_started|completed`, `verification`, `policy`, `approval`, `clarification`, `replan`.
- **Result:** `artifacts` is `[{name, content}]`; `findings` and `open_questions` are string arrays; `tasks[]` is `{key, title, skill, objective, depends_on, mutating, write_scope, max_attempts, high_impact}`.
- **Write scope:** a list of repository-relative paths; a trailing `/` means directory prefix, otherwise exact file. No globs.

## 3. Scenario Acceptance

- **Greenfield (A):** full lifecycle from requirements through release; PRD §3.5 behavior covered by tests; two parallel reviews join; required approvals complete; `make verify` passes; main tree changes only through `apply`.
- **Brownfield (B):** impact analysis identifies affected modules/files/APIs/data flows/tests/risks; alias enhancement and bug fix pass with existing tests; injected retry, fallback, rollback, and review-driven replanning appear in events; `make verify` passes. A separate fault run shows the policy violation rolled back and the workflow `failed`.
- **Ambiguous (C):** requirements stage raises blocking questions; workflow does not proceed to design/implementation until a human clarification answer is recorded and incorporated; safe stop/resume preserves state/budgets; `make verify` passes.
- Real-provider runs are labeled `REAL_PROVIDER`; deterministic mock/controlled-fault tests are labeled `MOCK`/`CONTROLLED_FAULT` and never presented as real agent execution.

## 4. Verification and Provider Smoke Test Plan

- Deterministic Go tests use the standard library with `-race` and coverage; Java tests use JUnit 5, temporary directories, injected `Clock`, Spotless, SpotBugs, and JaCoCo. Default tests must not require network access, provider credentials, or local machine state.
- Required commands: `make test-module MODULE=orchestrator|shortener`, `make test`, `make verify-module MODULE=...`, and `make verify` before final delivery. Never disable/weaken tests, race detection, SpotBugs, Spotless, or budgets.
- Fresh-checkout setup verification: on final delivery, verify README setup from a fresh checkout (install hooks, `make verify`) so setup instructions are backed by observation.
- Risks, trade-offs, assumptions, and limitations are maintained in `docs/PRD.md` §4; this plan tracks the verification and implementation tasks that mitigate them.
- Each approved task uses one noninteractive Claude Code one-shot `-p` invocation with structured JSON output. Preflight (D7) is mandatory before real mutating execution. Provider smoke tests in the automated suite stay opt-in and read-only (`RUN_PROVIDER_SMOKE=1`):
    - Primary profile: Claude Code `claude --model sonnet -p ...` (configurable) through native subscription login; verify structured JSON output and read-only tool confinement.
    - Fallback profile: `ollama launch claude --model deepseek-v4.1-flash:1214-cloud ...` with the same `-p` invocation flags (configurable, existing Ollama authentication, isolated temporary configuration); verify structured JSON output and no global configuration mutation.
    - Verify redaction and allowlisted environment isolation; failures block real-provider scenarios and are reported honestly.
- No real provider implementation tasks are dispatched during planning.

## 5. Reliability Metric Definitions

Metrics are computed only from recorded execution events (no separate reporting subsystem):

- **Success rate:** completed workflows / (completed + failed) terminal workflows; `N/A` when no terminal workflows.
- **Retry frequency:** workflows with at least one retry event / terminal workflows; raw retry count also reported.
- **Rollback frequency:** workflows with at least one rollback event / terminal workflows; raw rollback count also reported.
- **MTTR:** mean elapsed time from a recovery-started event to its matching recovery-completed event (successful retry/fallback recovery); unrecovered failures are excluded and reported separately.
- **End-to-end latency:** mean elapsed time from workflow start to terminal completion/failure.
- **Origin separation:** counts of task attempts/workflows by `REAL_PROVIDER`, `MOCK`, and `CONTROLLED_FAULT`.

## 6. Assessment Traceability

| Brief requirement/deliverable               | Components                                                                                       | Tasks          | Verification/evidence                                                      |
| ------------------------------------------- | ------------------------------------------------------------------------------------------------ | -------------- | -------------------------------------------------------------------------- |
| A1 Requirement understanding/ambiguity      | Workflow requirements stage, approval clarification                                              | T3, T5, T7c    | Unit tests; Scenario C clarification evidence                              |
| A2 Task decomposition/dependency validation | Planning stage, workflow graph validation                                                        | T3, T5         | Plan validation tests; plan/events                                         |
| A3 Codebase reasoning (brownfield)          | Architecture/impact stage, workspace context/artifacts                                           | T4, T5, T7b    | Scenario B impact artifact and tests                                       |
| A4 Workflow orchestration                   | Workflow engine, provider executor, state/events, approval, workspace, policy/verification gates | T1–T6, S       | Deterministic integration/race tests; Scenarios A/B/C; metrics from events |
| A5 Engineering output generation            | Implementation/testing/documentation stages, shortener                                           | T5–T7c         | `make verify`; scenario artifacts, tests, API/schema/docs                  |
| A6 Validation and risk control              | Deterministic gates, policy checks, review/release                                               | T3, T5, T6, T8 | Negative-path/policy/rollback tests; final verification; documented risks  |
| A7 Controlled autonomy                      | Approval/clarification checkpoints, provider restrictions, budgets                               | T2, T5, T6     | Approval/staleness/rejection tests; preflight confinement checks           |
| A8 Final engineering summary                | Release stage, `docs/ASSESSMENT.md`                                                              | T8             | Written only after actual final verification/demonstrations                |
| D1 Working prototype                        | Orchestrator + shortener + Makefile                                                              | T1–T8          | Build/test/verify + scenario runs                                          |
| D2 Architecture overview                    | `docs/PRD.md`, `docs/DECISIONS.md`                                                               | Planning       | Human planning review/approval                                             |
| D3 Three scenarios                          | Scenario workflows                                                                               | T7a–T7c, T8    | Scenario acceptance + actual evidence under `var/`                         |
| D4 Setup instructions                       | `README.md`, Makefile                                                                            | T1–T8          | Fresh-checkout instructions verified                                       |
| D5 Testing approach/limitations/trade-offs  | This plan, PRD risks, final report                                                               | T8             | Actual commands/results and honest limitations                             |

## 7. Implementation Approval Checkpoint

The owner approved the planning documents, including decisions D2–D11 and the PRD §3.5 shortener scope.

**STOP — implementation has not been authorized to start.** It begins only on the owner’s explicit instruction. That instruction also authorizes live provider calls (preflight, S, scenarios) and one implementation commit after successful final verification, with no intermediate commits and no push. Orchestrator approval prompts are answered by the owner in a terminal.

## 8. Independent Planning Review

- **Provenance:** native EGM 0.1.1 reviewers `egm-zoom-out` (Stage 5) and `egm-implementation-readiness` (Stage 9), fresh read-only contexts without the drafting history. The full `egm-review` lifecycle was not run. One targeted Stage 9 re-review followed the first corrections.
- **Counts:** Stage 5: 2 P0, 8 P1, 3 P2. Stage 9: 1 P0, 11 P1, 3 P2 (overlapping). Re-review: 1 P0, 6 P1.
- **Status key:** _Re-reviewed_ = the correction was in the re-review’s scope and it raised no P0/P1 on it. _Agent-only_ = corrected by the drafting agent afterwards, with no independent check.

| Material finding                                      | Correction                              | Status                                           |
| ----------------------------------------------------- | --------------------------------------- | ------------------------------------------------ |
| Output never reaches the repository (P0)              | `apply`, D6                             | Re-reviewed                                      |
| Product last, no cut order (P0)                       | S, §2                                   | Agent-only                                       |
| Planning wording blocks agents                        | `AGENTS.md` §1, T0                      | Agent-only                                       |
| Impossible parallel greenfield tasks                  | Two parallel reviews                    | Re-reviewed                                      |
| Task graph unapproved; weak validation                | Graph approval, required tasks          | Re-reviewed                                      |
| Agent confinement unspecified                         | D7 flags; preflight                     | Flags re-reviewed; preflight agent-only, unrun   |
| Unreviewed code runs unconfined                       | D8 sandbox                              | Agent-only; observed on the foundation           |
| Format failures; check order                          | Engine formats between diff checks      | Agent-only                                       |
| No fault injection; policy fault ends scenario B (P0) | `--inject-fault`, separate failing run  | Agent-only                                       |
| Shortener undefined                                   | PRD §3.5                                | Re-reviewed; error and coverage lines agent-only |
| Missing contracts                                     | §2.1                                    | Re-reviewed                                      |
| Replanning underspecified                             | PRD §3.3, D9                            | Agent-only                                       |
| Unsafe workspace copy and policy bypass               | D6                                      | Re-reviewed                                      |
| Release lacks evidence                                | `make verify` result in release context | Agent-only                                       |
| Evidence only under `var/`                            | T8 report                               | Re-reviewed                                      |

- **Not adopted (optional or owner constraint):** second Claude model instead of Ollama; committed per-scenario evidence files; counting every attempt after a graceful stop.
