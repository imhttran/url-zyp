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

| Assessment requirement                          | Implementation and observed evidence                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| ----------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A1 Requirement understanding and ambiguity      | Requirements tasks produce normalized artifacts and blocking `open_questions`; Scenario C workflow `20261221-064026-10d2f722` recorded five operator clarification answers at `2026-12-21T07:14:17Z` before design/implementation proceeded.                                                                                                                                                                                                                                                                                                                                      |
| A2 Task decomposition and dependency validation | Planning produces validated DAG tasks with skills, write scopes, retry budgets, and high-impact flags; Scenarios A/B/C ran validated plan revisions, including Scenario B's review-driven revision 2 approval.                                                                                                                                                                                                                                                                                                                                                                    |
| A3 Brownfield codebase reasoning                | Scenario B workflow `20261221-051336-75c09348` ran impact analysis in parallel with requirements and used the existing codebase/artifacts; Scenario C also ran brownfield impact analysis.                                                                                                                                                                                                                                                                                                                                                                                        |
| A4 Workflow orchestration                       | Engine, JSON state/events, dependency scheduling, bounded parallel reads/review batches, joins, approvals/clarifications, retries/fallback/rollback, stop/resume, replans, policy gates, audit events, and metrics are implemented and exercised by the three scenarios and deterministic tests. Clause-by-clause coverage, upstream-change replanning verification, decision lineage, metric definitions, and limitations are in [Critical Differentiator — Workflow Orchestration Requirement Coverage](#critical-differentiator--workflow-orchestration-requirement-coverage). |
| A5 Engineering output generation                | Shortener production code, JUnit 5 tests (149 total), `shortener/openapi.yaml`, `shortener/README.md`, and root README updates were produced in isolated workspaces, verified, approved, and applied.                                                                                                                                                                                                                                                                                                                                                                             |
| A6 Validation and risk control                  | Diff/write-scope/protected-path/secret/read-only/source-fingerprint checks; sandboxed formatting and `make verify-module`/`make verify`; independent review tasks; EGM implementation review and targeted fixes are recorded.                                                                                                                                                                                                                                                                                                                                                     |
| A7 Controlled autonomy                          | Human design/plan/release approvals and high-impact task approvals were recorded with subject hashes and tokens; clarifications were operator-provided; agents could not approve their own work.                                                                                                                                                                                                                                                                                                                                                                                  |
| A8 Final engineering summary                    | This report records actual workflow evidence, approvals, failure analysis, metrics, verification, EGM disposition, security boundaries, and limitations.                                                                                                                                                                                                                                                                                                                                                                                                                          |

## Critical Differentiator — Workflow Orchestration Requirement Coverage

This closing review evaluates Requirement 4 (A4) clause by clause against the
implementation, deterministic automated tests, and the sanitized scenario
evidence in [plans.md](evidence/plans.md) and
[execution-records.json](evidence/execution-records.json). It is an evidence
review, not a new feature phase: no application or orchestration business logic
was changed, no historical execution record was rewritten, and no live-provider
run was repeated. The status definitions are **Demonstrated** (supported by
actual scenario execution evidence), **Verified** (supported by implementation
and deterministic automated tests), **Qualified** (implemented with a material,
documented limitation), and **Gap** (mandatory behavior lacks sufficient
implementation or verification evidence).

### Requirement 4 clause-by-clause coverage

| Requirement clause                                 | Implementation reference                                                                                                                                                                                                                                                                                                         | Automated verification                                                                                                                                                                                                                                                                                                                                             | Scenario evidence                                                                                                                                                                                                                                                      | Status and limitations                                                                                                                                                                                                                                                                                                                                                       |
| -------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Complete SDLC lifecycle                            | `.agents/skills/*/SKILL.md`; `workflow.SeedTaskSpecs` and `workflow.ValidatePlan` (`orchestrator/internal/workflow/graph.go`); `skill.ValidateTree`; `workflow.finalizeApproved` and `workflow.Apply`                                                                                                                            | `TestValidateTreeCanonicalSkills`; `TestValidatePlan`; `TestWorkflowSuccessApplyAndIsolation`; `TestClarificationFlowAndLimit`                                                                                                                                                                                                                                     | Scenarios A/B/C plans and applied workflows include requirements, architecture/impact, planning, implementation, testing, documentation, review, and release stages; `plans.md` and applied workflow IDs in `execution-records.json`                                   | **Demonstrated.** All lifecycle stages are present in the three applied workflows; every plan requires implementation, testing, documentation, review, and release, with release depending on all other tasks.                                                                                                                                                               |
| Non-linear execution                               | `session.run`, `readyTasks`, `selectBatch`, `triggerReplan`, `completePendingClarification`, and `stop` (`orchestrator/internal/workflow/engine.go`)                                                                                                                                                                             | `TestParallelReadsAndMutatingExclusivity`; `TestReviewReplanAndLimit`; `TestUpstreamArtifactChangeReplansWithGovernance`; `TestClarificationDuringImplementationReplansUpstream`; `TestSafeStopAndResume`                                                                                                                                                          | Scenario A parallel reviews plus SIGINT stop/resume; Scenario B controlled retry/fallback and review replan; Scenario C clarification, stop/resume, and real fallback                                                                                                  | **Demonstrated.** Execution branches on dependencies, approvals, clarifications, failures, signals, and replans; concurrency is bounded and local, not distributed.                                                                                                                                                                                                          |
| Persistent workflow state                          | `state.State`, `Store.Save`, and `Store.Load` (`orchestrator/internal/state/state.go`)                                                                                                                                                                                                                                           | `TestStateSaveLoadAtomic`; `TestSafeStopAndResume`; `TestWorkflowSuccessApplyAndIsolation`                                                                                                                                                                                                                                                                         | Scenario A `workflow_stopped` seq 27 and `workflow_started` resumed seq 28; Scenario C seq 21/22 and seq 35/36; applied records retain workflow/plan/source data                                                                                                       | **Demonstrated.** Atomic `state.json` under local `var/workflows/<id>/`; single-writer local storage only; no database or distributed persistence.                                                                                                                                                                                                                           |
| Explicit dependency graph                          | `state.TaskSpec.DependsOn`; `workflow.SeedTaskSpecs`; `workflow.ValidatePlan`; `readyTasks`                                                                                                                                                                                                                                      | `TestValidatePlan`; `TestParallelReadsAndMutatingExclusivity`; `TestWorkflowSuccessApplyAndIsolation`                                                                                                                                                                                                                                                              | `plans.md` task tables show `DependsOn` for A, B revision 2, and C; release joins both reviews in A and B/C lifecycle graphs                                                                                                                                           | **Demonstrated.** The engine schedules only dependency-ready tasks; seed planning tasks exist before the generated graph is approved.                                                                                                                                                                                                                                        |
| Dependency graph validation                        | `workflow.ValidatePlan` (`graph.go`) rejects empty/duplicate/colliding tasks, invalid skills, missing lifecycle tasks, unknown dependencies, self-dependencies, cycles, release-not-ancestor graphs, multiple releases, invalid scopes, and budgets outside 1..3                                                                 | `TestValidatePlan` covers `empty`, `duplicate key`, `seed collision`, `unknown skill`, `missing required`, `unknown dependency`, `self dependency`, `cycle`, `release not ancestor`, `two releases`, `mutating without scope`, `read-only with scope`, `review mutating`, `protected scope`, `bad attempts`, `bad attempts high`, and `no mutating implementation` | Plans A/B/C were accepted after validation; Scenario B replan revision 2 was regenerated and revalidated; deterministic upstream replan test validates a revised graph with a new task                                                                                 | **Verified.** Validation is deterministic; an invalid-plan scenario failure is not present in applied scenario evidence.                                                                                                                                                                                                                                                     |
| Entry gates                                        | `readyTasks`; `session.handlePending`; `handleOpenQuestions`; `approvalGate`; `processAttemptResult` result/status checks                                                                                                                                                                                                        | `TestClarificationFlowAndLimit`; `TestApprovalPendingNonTTYAndResume`; `TestOperatorApprovalValidNoninteractiveFlow`; `TestUpstreamArtifactChangeReplansWithGovernance`                                                                                                                                                                                            | Scenario C blocked on five clarifications before design/implementation; Scenario A/B blocked at design/plan approvals; Scenario B plan revision 2 was rejected before approval                                                                                         | **Demonstrated.** Unresolved clarifications, pending approvals, invalid results, and dependency gaps block dependent work; local TTY/operator-token model.                                                                                                                                                                                                                   |
| Exit gates                                         | `processAttemptResult`; `processReadOnlyResult`; `processMutatingResult`; `ensureReadOnlyIntegrity`; `approvalGate`; `finalizeApproved`; `Verifier` in `verify.go`                                                                                                                                                               | `TestVerificationFailureRollbackAndRetry`; `TestPolicyViolationsAndControlledFaults`; `TestWorkflowSuccessApplyAndIsolation`; `TestApprovalRejectionRetryAndExhaustion`; `TestOperatorTaskApprovalBindsStagedDiff`                                                                                                                                                 | Scenario A verification events seq 15, 20, 23, 34, 40 and release approval seq 43; B controlled verify/fallback/replan; C review and release approvals                                                                                                                 | **Demonstrated.** Verification, policy, result-schema, review, and release checks are engine-owned; agents cannot certify their own work.                                                                                                                                                                                                                                    |
| Sequential execution                               | `selectBatch` runs a mutating or high-impact task alone; `processMutatingResult` checks diff, formats, verifies, and checkpoints                                                                                                                                                                                                 | `TestParallelReadsAndMutatingExclusivity` subtest `mutating tasks are exclusive`; `TestSelectBatchRunsHighImpactTasksAlone`; `TestVerificationFailureRollbackAndRetry`                                                                                                                                                                                             | Applied workflows serialize implementation, testing, and documentation mutations; timestamps/events in `execution-records.json`; parallel evidence section                                                                                                             | **Demonstrated.** Mutating tasks never overlap; high-impact tasks run alone; local workspace serialization.                                                                                                                                                                                                                                                                  |
| Parallel execution                                 | `selectBatch` selects at most two read-only tasks; `executeBatch` runs bounded goroutines; `readyTasks` exposes independent branches                                                                                                                                                                                             | `TestParallelReadsAndMutatingExclusivity` subtest `seed read-only tasks overlap and join`                                                                                                                                                                                                                                                                          | Scenario A `review-correctness` and `review-security` started at seq 25/26 (04:40:41.102851Z and 04:40:41.110891Z); Scenario B requirements and impact run in parallel; maximum observed concurrency 2                                                                 | **Demonstrated.** Bounded to two concurrent tasks; local in-process goroutines only.                                                                                                                                                                                                                                                                                         |
| Synchronization and dependency joins               | `readyTasks` requires all dependencies done; `run` waits for the batch with `sync.WaitGroup`; `ValidatePlan` requires release to be an ancestor of every task                                                                                                                                                                    | `TestParallelReadsAndMutatingExclusivity`; `TestValidatePlan`; `TestWorkflowSuccessApplyAndIsolation`; `TestUpstreamArtifactChangeReplansWithGovernance`                                                                                                                                                                                                           | Scenario A release began after both review `task_completed` events seq 31/32; B/C release joins the review tasks; parallel evidence section                                                                                                                            | **Demonstrated.** Join is explicit through dependencies; a missing dependency/deadlock fails closed (`no runnable tasks`).                                                                                                                                                                                                                                                   |
| Cross-stage context                                | `prompt.BuildPrompt` and `promptAncestors` (`prompt.go`); `State.LatestArtifacts`; `storeTaskResult`; `completePendingClarification` feedback and clarification answers                                                                                                                                                          | `TestBuildPromptTruncationAndContext`; `TestParallelReadsAndMutatingExclusivity` (impact artifact in architecture prompt); `TestReleasePromptContainsEvidenceBoundaryAndReportPaths`; clarification tests                                                                                                                                                          | A/B/C downstream plans and artifacts build on upstream artifacts; `plans.md`; Scenario C clarification answers appear in the rerun path; raw prompts are not exported                                                                                                  | **Verified.** Prompt construction and ancestry are deterministic and tested; raw prompt/transcript context is intentionally absent from sanitized evidence and bounded truncation is documented.                                                                                                                                                                             |
| Decision and artifact lineage                      | `State.Artifacts` (`Task`, `Name`, `Revision`, `Attempt`, `Path`, `Digest`), `State.Approvals` (`Kind`, `Task`, `SubjectHash`, `Revision`, `Decision`, `At`), `State.Clarifications`; `StoreArtifact`; `FindApproval`                                                                                                            | `TestArtifactPathEscapeRejectedAndDigest`; `TestWorkflowSuccessApplyAndIsolation`; `TestOperatorApprovalValidNoninteractiveFlow`; `TestOperatorApprovalStaleRejected`; `TestWorkflowApplyAndRefusals`                                                                                                                                                              | Sanitized lineage below for Scenario A; approvals/clarifications/artifacts for A/B/C in `execution-records.json`; applied diff/source fingerprints                                                                                                                     | **Demonstrated.** Hashed artifacts and decision records are preserved across retries and replans; local audit only; sanitized export omits Git checkpoint commit IDs.                                                                                                                                                                                                        |
| Human approval checkpoints for high-impact actions | `approvalGate`; `pendingApprovalValid`; `completePendingApproval`; `approval.RecordDecision`; `State.Approval*`; high-impact branch in `processMutatingResult` and `processReadOnlyResult`                                                                                                                                       | `TestOperatorApprovalValidNoninteractiveFlow`; `TestOperatorRejectionRetriesWithFeedback`; `TestOperatorApprovalDuplicateRejected`; `TestOperatorApprovalMismatchAndUnauthorized`; `TestOperatorApprovalStaleRejected`; `TestOperatorTaskApprovalBindsStagedDiff`; `TestApprovalPendingNonTTYAndResume`                                                            | Scenario A 4 approvals; Scenario B 7 approvals including rejected plan rev2 and task rev2; Scenario C 4 approvals plus clarification; approval subjects/timestamps in `execution-records.json`                                                                         | **Demonstrated.** Approvals bind workflow, kind, task, revision, subject hash, and per-checkpoint token; worker agents have no approval channel; local single-operator trust model.                                                                                                                                                                                          |
| Bounded retries                                    | `prepareBatch` enforces `MaxAttempts`; `handleFailure` records retry feedback and schedules bounded retries; `ValidatePlan` limits `MaxAttempts` to 1..3                                                                                                                                                                         | `TestRetryAndFallback`; `TestVerificationFailureRollbackAndRetry`; `TestPolicyViolationsAndControlledFaults`; `TestReviewReplanAndLimit`; `TestUpstreamArtifactChangeReplansWithGovernance`                                                                                                                                                                        | Scenario B controlled `verify_fail` retry and documentation timeouts; Scenario C real 429 primary retries; `retry` events in `execution-records.json`                                                                                                                  | **Demonstrated.** Per-task/per-revision budgets are fixed; retries preserve corrective feedback; no budget was silently increased for tests or scenarios.                                                                                                                                                                                                                    |
| Provider fallback                                  | `handleFailure` schedules one fallback only for eligible timeout/unavailable failures after primary budget is exhausted; `provider.RunPreflight` can disable fallback; `FallbackUsed` and `FallbackEnabled`                                                                                                                      | `TestRetryAndFallback`; `TestClaudeFailureClassification`; `TestPreflightFailClosed`; `TestClaudeTimeoutAndCancel`                                                                                                                                                                                                                                                 | Scenario B documentation attempt 3 via DeepSeek after controlled timeouts; Scenario C requirements/impact/architecture fallback after real Claude 429; fallback events seq 11/13/31 etc.                                                                               | **Demonstrated.** One bounded fallback attempt; never bypasses approvals, policy, verification, or retry budgets; real execution depends on macOS/preflight and is nondeterministic.                                                                                                                                                                                         |
| Rollback                                           | `session.rollbackWorkspace`; `policyViolation`; `handleFailure`; `Workspace.Clean`, `Checkpoint`, and `ResetTo`; source-fingerprint failure path                                                                                                                                                                                 | `TestVerificationFailureRollbackAndRetry`; `TestPolicyViolationsAndControlledFaults`; `TestCheckpointRollbackAndApply`; `TestWorkflowApplyAndRefusals`; `TestSafeStopAndResume`                                                                                                                                                                                    | Scenario B `verify_fail` rollback seq 19; historical failed source-change workflow documented; rollback/recovery events in evidence; optional out-of-scope fault workflow not run                                                                                      | **Demonstrated.** Checkpoint restore covers mutating work and failed verification/policy paths; workspace copy is not an OS security boundary; optional live out-of-scope workflow remains unexecuted.                                                                                                                                                                       |
| Safe stop                                          | `session.stop`; CLI `signalContext`; process-group cancellation in `workspace.ExecRunner`                                                                                                                                                                                                                                        | `TestSafeStopAndResume`; `TestExecRunnerTimeoutAndProcessGroup`                                                                                                                                                                                                                                                                                                    | Scenario A `workflow_stopped` seq 27 04:40:48.251588Z and resumed seq 28 04:41:18.498135Z; Scenario C stopped seq 21/35 and resumed seq 22/36                                                                                                                          | **Demonstrated.** SIGINT/SIGTERM stops provider/verification groups, restores in-flight mutating checkpoints, persists state; hard-crash semantics are separately documented.                                                                                                                                                                                                |
| Resume and recovery                                | `Engine.Resume`; `reopenFailedTasks`; `session.recoverOnResume`; `startRecovery`/`completeRecovery`; `Workspace.Open`                                                                                                                                                                                                            | `TestSafeStopAndResume`; `TestFailedWorkflowResumeUsesRemainingBudget`; `TestFailedWorkflowResumeRefusesExhaustedBudget`; `TestOperatorApprovalStaleRejected`                                                                                                                                                                                                      | Scenario A release failed attempt 1 and recovered on attempt 2 (seq 38–44); Scenario A/C stop/resume; Scenario B plan rejection retry seq 50–56; recovery metrics                                                                                                      | **Demonstrated.** Failed-workflow recovery requires remaining budget and non-unrecoverable failure; attempts/history are not reset; local single-writer operation.                                                                                                                                                                                                           |
| Security policy guardrails                         | `CheckDiff`, `IsProtectedPath`, `ValidateScopeEntry`, `PathInScope`, `SecretFindings` (`workspace/policy.go`); `SandboxProfile`/`ExecRunner`; provider allowlists and `RedactSecrets`; `skill.ValidateTree`                                                                                                                      | `TestPolicyChecks`; `TestSandboxProfileContainsDenials`; `TestSandboxUsesInlineProfileAndNeverWritesIt`; `TestWorkspaceGitIgnoresTamperedDotGitFile`; `TestSandboxProfileAncestorMetadata`; `TestExecRunnerTimeoutAndProcessGroup`; `TestPreflightFailClosed`; `TestRedaction`; `TestPolicyViolationsAndControlledFaults`                                          | Scenario A release policy violation seq 35–37 and governed recovery; A/B/C workspace/verification gates; historical source-change failures in `ASSESSMENT`; preflight/smoke historical results                                                                         | **Demonstrated.** Engine-owned write-scope/protected-path/secret/read-only/source checks plus provider preflight and sandbox; `sandbox-exec` is deprecated and allow-by-default, workspace copies are not OS boundaries, and applied code runs unsandboxed.                                                                                                                  |
| Compliance-related controls                        | Approval/clarification records, protected paths, secret scanning, read-only integrity, source fingerprint, `approval.RecordDecision`, event log, `Apply` checks                                                                                                                                                                  | Approval, policy, audit, and apply tests above (`TestOperatorApproval*`, `TestPolicyViolationsAndControlledFaults`, `TestWorkflowApplyAndRefusals`, `TestEventSequenceMonotonicAcrossReopen`, `TestArtifactPathEscapeRejectedAndDigest`)                                                                                                                           | Scenario A/B/C approval/clarification/event trails; applied records; no regulatory certification or immutable compliance archive                                                                                                                                       | **Qualified.** Prototype governance supports audit/change control; no enterprise RBAC/SSO, WORM retention, regulatory certification, or multi-operator compliance workflow (explicitly out of scope).                                                                                                                                                                        |
| Change control                                     | Protected paths and write scopes (`policy.go`); `Apply` checks release approval, diff hash, and source fingerprint; plan/task approval gates; rejection and stale-approval paths                                                                                                                                                 | `TestPolicyViolationsAndControlledFaults`; `TestWorkflowApplyAndRefusals`; `TestOperatorTaskApprovalBindsStagedDiff`; `TestReviewReplanAndLimit`; `TestUpstreamArtifactChangeReplansWithGovernance`                                                                                                                                                                | Scenario A/B/C release approvals and `applied` records with diff hash, source fingerprint, approval time, and applied time; Scenario B rejected plan rev2; protected paths unchanged                                                                                   | **Demonstrated.** Main tree is unchanged until approved `apply`; `apply` never commits; source fingerprint, diff hash, and approval revision bind the applied change; protected path list is fixed in code.                                                                                                                                                                  |
| Audit observability                                | `Event`, `EventLog.OpenEvents`, `Append`, `ReadEvents`, and `Event*` constants (`orchestrator/internal/state/events.go`); `session.emit`                                                                                                                                                                                         | `TestEventSequenceMonotonicAcrossReopen`; `TestReadEventsIgnoresIncompleteFinalLine`; `TestWorkflowSuccessApplyAndIsolation`; metrics tests                                                                                                                                                                                                                        | Scenario A 45 events, Scenario B 80 events, Scenario C 68 events in `execution-records.json`; approval, clarification, verification, retry, fallback, rollback, replan, and recovery events observed                                                                   | **Qualified.** Application-level append-only JSONL with fsync and monotonic sequence; local audit/traceability, not WORM, tamper-proof, RBAC, or distributed immutable storage; sanitized export is an allowlisted subset and omits raw provider output/tokens.                                                                                                              |
| Execution traceability                             | `State.ID`, task attempts/feedback/results/hashes, `ArtifactRef`, `Approval`, `Clarification`, events; `orchestrator status`/`metrics` commands                                                                                                                                                                                  | `TestWorkflowSuccessApplyAndIsolation`; `TestArtifactPathEscapeRejectedAndDigest`; `TestStateSaveLoadAtomic`; `TestOperatorApprovalValidNoninteractiveFlow`; `TestMetricsFromFixedEvents`                                                                                                                                                                          | Lineage below; workflow IDs, plan revisions, approvals, digests, and applied records in `execution-records.json`; failed/superseded workflow accounting in historical metrics                                                                                          | **Demonstrated.** Local structured traceability is complete enough to reconstruct decisions and artifacts; sanitized evidence omits raw prompts/transcripts, tokens, and Git checkpoint commit IDs; full local `var/` state is not committed.                                                                                                                                |
| Workflow and task success rates                    | `state.ComputeMetrics` (`SuccessRate`, `TaskSuccessRate`, final task outcomes) and `cmdMetrics`                                                                                                                                                                                                                                  | `TestMetricsFromFixedEvents`; `TestMetricsFinalTaskOutcomeAndAttemptDedup`; `TestMetricsTerminalFrequencyAndReusedRecovery`                                                                                                                                                                                                                                        | `metrics` in `execution-records.json`: 10 workflows, 7 terminal, 3 completed, 4 failed, success `3/7 = 0.428571`; 48 completed / 3 failed tasks, `48/51 = 0.941176`                                                                                                    | **Demonstrated.** Workflow success uses terminal workflows only; task success uses final outcome per task key; historical stopped/superseded workflows affect preserved denominators as documented.                                                                                                                                                                          |
| Retry frequency                                    | `ComputeMetrics` (`RetryWorkflows`, `RetryEvents`, `RetryFrequency`)                                                                                                                                                                                                                                                             | `TestMetricsFromFixedEvents`; `TestMetricsTerminalFrequencyAndReusedRecovery`                                                                                                                                                                                                                                                                                      | 6/7 terminal workflows = `0.857143`; 25 retry events in `execution-records.json`                                                                                                                                                                                       | **Demonstrated.** Workflow-level frequency over terminal workflows; raw event count also reported; includes controlled faults and real retries as recorded.                                                                                                                                                                                                                  |
| Rollback frequency                                 | `ComputeMetrics` (`RollbackWorkflows`, `RollbackEvents`, `RollbackFrequency`)                                                                                                                                                                                                                                                    | `TestMetricsFromFixedEvents`; `TestMetricsTerminalFrequencyAndReusedRecovery`                                                                                                                                                                                                                                                                                      | 4/7 terminal workflows = `0.571429`; 7 rollback events in `execution-records.json`                                                                                                                                                                                     | **Demonstrated.** Same terminal-workflow denominator; raw rollback event count reported; historical events unchanged.                                                                                                                                                                                                                                                        |
| Mean time to recovery (MTTR)                       | `ComputeMetrics` matching `recovery_started`/`recovery_completed` `recovery_id` records (`recoveryRecord`)                                                                                                                                                                                                                       | `TestMetricsFromFixedEvents`; `TestMetricsFinalTaskOutcomeAndAttemptDedup`; `TestMetricsTerminalFrequencyAndReusedRecovery`                                                                                                                                                                                                                                        | 1587.87 s mean, 18 recovered, 27 unrecovered in `execution-records.json`                                                                                                                                                                                               | **Demonstrated.** Successful recoveries only; unrecovered recoveries counted separately; historical pre-fix recovery-ID accounting artifacts remain.                                                                                                                                                                                                                         |
| End-to-end latency                                 | `ComputeMetrics` workflow start to terminal completion/failure timestamps                                                                                                                                                                                                                                                        | `TestMetricsFromFixedEvents`; `TestMetricsTerminalFrequencyAndReusedRecovery`                                                                                                                                                                                                                                                                                      | Mean 4757.53 s over 7 terminal workflows in `execution-records.json`; human approval wait time included; nonterminal workflows excluded                                                                                                                                | **Demonstrated.** Terminal workflows only; includes human approval wait; local timestamps; historical values preserved unmodified.                                                                                                                                                                                                                                           |
| Dynamic replanning when upstream outputs change    | `applyCandidatePlan` sets `State.PlanUpstream`; `finishTask` compares seed artifact digest with `PlanUpstream` and calls `triggerReplan(..., "upstream_<task>_changed", ...)`; `completePendingClarification` reruns requirements for downstream implementation/review clarification; `ValidatePlan` validates the revised graph | `TestClarificationDuringImplementationReplansUpstream`; `TestUpstreamArtifactChangeReplansWithGovernance` (subtests `upstream digest change requires fresh approval and preserves lineage` and `upstream replanning is bounded by the configured limit`); `TestReviewReplanAndLimit` covers review-driven contrast                                                 | No applied scenario contains an upstream-digest-driven replan; Scenario B `review_changes_required` replan is review-driven; deterministic tests exercise clarification → requirements rerun → changed digest → revision 2                                             | **Verified.** Implementation and deterministic tests cover upstream digest change independently of review `CHANGES_REQUIRED`; current trigger requires a rerunnable upstream task (requirements via downstream clarification), with no external artifact watcher/replacement API; bounded at two plan revisions; raw upstream context is not retained in sanitized evidence. |
| Fresh governance checks following replanning       | `triggerReplan` increments `PlanRevision`, removes prior non-seed tasks, clears `CandidatePlan`, resets planning; `processAttemptResult` calls `ValidatePlan`; `approvalGate`/`pendingApprovalValid`/`RecordDecision` bind revision/subject/token; `applyCandidatePlan` appends tasks only after approval                        | `TestReviewReplanAndLimit`; `TestUpstreamArtifactChangeReplansWithGovernance`; `TestOperatorApprovalStaleRejected`; `TestClarificationDuringImplementationReplansUpstream`                                                                                                                                                                                         | Scenario B replan event seq 45; plan rev2 subject `9d8d3a4b…` rejected seq 48, regenerated subject `f3642ea0…` approved seq 54, task rev2 subject `e3b0c442…` approved seq 61, release rev2 approved seq 77; upstream path has deterministic fresh-approval assertions | **Demonstrated for review-driven replan; Verified for upstream-driven replan.** Previous approvals are revision-bound and cannot authorize revision 2; revision 2 planning, task, and release approvals are fresh; no downstream revision 2 work runs before plan approval.                                                                                                  |
| Controlled agent autonomy                          | Lifecycle skills and bounded prompts (`prompt.go`); one-shot provider flags/allowlisted environment (`provider/config.go`, `provider/claude.go`); `RequirePreflight`; approval/clarification gates; task budgets; read-only/mutating restrictions                                                                                | Approval, clarification, retry, policy, and preflight tests above, including `TestOperatorApprovalMismatchAndUnauthorized`, `TestOperatorApprovalStaleRejected`, `TestClaudePermissionDenialReportsPathAndFailsClosed`, and `TestPreflightFailClosed`                                                                                                              | Scenarios A/B/C human approvals and clarifications; Scenario A governed recovery after provider permission denial; Scenario B rejected plan; no worker approval channel                                                                                                | **Demonstrated.** Local single-operator prototype with bounded agent tasks and explicit human authority; provider tool restrictions depend on preflight-proven confinement rather than an OS sandbox; real providers are nondeterministic and quota-dependent.                                                                                                               |

### Upstream-change replanning verification

The implementation detects an upstream artifact change independently of a review
returning `CHANGES_REQUIRED` through `finishTask` in
`orchestrator/internal/workflow/engine.go`: after a seed task (`requirements`,
`impact`, or `architecture`) completes, the engine compares its
`LastArtifactHash` with the digest recorded in `State.PlanUpstream` by
`applyCandidatePlan`. A mismatch calls `triggerReplan` with reason
`upstream_<task>_changed`. `triggerReplan` refuses a second replan by emitting a
`replan` event with outcome `limit_reached` and failing the workflow, otherwise
it increments `PlanRevision`, removes prior generated tasks, clears the
candidate plan, resets the seed `planning` task, and schedules the replan event.
The revised planning result is validated by `ValidatePlan` before the engine
asks for a fresh plan approval. `approvalGate`, `pendingApprovalValid`,
`RecordDecision`, and `applyCandidatePlan` bind approval to the current plan
revision, plan digest, subject hash, and approval token, and no new generated
tasks are created until the revision-2 plan is approved.

Two deterministic tests verify this path, in addition to the review-driven
regression test:

- **`TestClarificationDuringImplementationReplansUpstream`** (passes): a
  downstream implementation open question causes a clarification answer,
  requirements is rerun with a changed artifact digest, planning reruns at
  revision 2, requirements and implementation rerun, the clarification is
  preserved, and a `replan` event is emitted. This test is distinct from the
  review path because no review returns `CHANGES_REQUIRED`.
- **`TestUpstreamArtifactChangeReplansWithGovernance`** (new focused regression
  test; passes):
    - `upstream_digest_change_requires_fresh_approval_and_preserves_lineage`
      establishes approved design and plan revision 1, creates a downstream
      clarification that changes the requirements artifact, verifies revision 2
      is planned with a revised graph (`verify-clarified` task), verifies the old
      plan approval and old token cannot authorize revision 2, verifies no
      revision-2 downstream provider work executes before fresh plan approval,
      verifies fresh revision-2 plan and release approvals, verifies the revised
      graph executes, and verifies both requirements artifact records, both plan
      revisions, clarification history, and audit events remain preserved.
    - `upstream_replanning_is_bounded_by_the_configured_limit` changes the
      requirements artifact again during revision 2 and verifies the workflow
      fails with a `replan` event outcome `limit_reached` and reason
      `upstream_requirements_changed`.
- **Review-driven contrast:** `TestReviewReplanAndLimit` covers
  `CHANGES_REQUIRED` and controlled `changes_required` triggering revision 2,
  the replan limit, and fresh plan approval; Scenario B
  (`20261221-051336-75c09348`) demonstrates the same governance in an applied
  run: review `changes_required` replan event seq 45, plan revision 2 subject
  `9d8d3a4b…` rejected at seq 48, regenerated plan subject `f3642ea0…` approved
  at seq 54, revision-2 task approval subject `e3b0c442…` at seq 61, and
  revision-2 release approval subject `6d9fa48d…` at seq 77.

**Limitation:** the current workflow has no external artifact-replacement
command or filesystem watcher; an upstream digest change is detected when a
seed task is rerun (currently `requirements` via downstream implementation or
review clarification). `architecture` and `impact` seed tasks are not rerun
after plan approval by an existing workflow path. The detection logic itself is
generic over seed tasks, and the two-plan-revision limit is enforced. No live
provider scenario was executed to duplicate this deterministic verification.

### Sanitized end-to-end decision lineage

This lineage uses the applied Scenario A workflow
`20261221-042225-638d16a7` (`request_file` `scenarios/greenfield.md`, created
`2026-12-21T04:22:25.976645Z`) from
[execution-records.json](evidence/execution-records.json). Digest values are
SHA-256 prefixes copied from that file; full values remain in the file. No raw
prompts, transcripts, tokens, credentials, or workspace copies are included.

| Lineage step                          | Sanitized evidence                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| ------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Engineering requirement               | `scenarios/greenfield.md`; workflow `20261221-042225-638d16a7`; `workflow_started` seq 1 at `2026-12-21T04:22:26.152931Z` with `plan_revision: 1`, `brownfield: false`, `fallback_enabled: true`                                                                                                                                                                                                                                                                                                               |
| Requirements artifact                 | Task `requirements`, artifact `requirements.md` revision 1 attempt 1, digest `c25b0b77…`, created `2026-12-21T04:24:31.681964Z`; `task_started` seq 3 at `04:23:58.613236Z`; `task_completed` seq 4 at `04:24:31.697627Z` (`COMPLETED`, `REAL_PROVIDER`)                                                                                                                                                                                                                                                       |
| Architecture decision                 | Task `architecture`, artifact `design.md` revision 1 attempt 1, digest `fb96f75b…`, created `2026-12-21T04:25:37.456631Z`; `task_started` seq 5 at `04:24:31.707725Z`; approval requested seq 6 at `04:25:37.472455Z`                                                                                                                                                                                                                                                                                          |
| Human design approval                 | Approval record `kind: design`, task `architecture`, subject `59f4b7c8…`, revision 1, decision `approved`, actor `human`, at `2026-12-21T04:27:15.504601Z`; event seq 8 `approval` `approved` at `04:27:15.50462Z`; task completed seq 9 at `04:27:15.521566Z`                                                                                                                                                                                                                                                 |
| Generated task plan and plan revision | Task `planning`, artifact `task-plan.md` revision 1 attempt 1, digest `d5d1dc90…`, created `2026-12-21T04:27:45.246637Z`; `plan_digest` `248a2a4f…`; `task_started` seq 10 at `04:27:15.529609Z`; plan approval requested seq 11 at `04:27:45.264344Z`; task completed seq 13 at `04:34:55.543915Z` with `plan_revision: 1`                                                                                                                                                                                    |
| Human plan approval                   | Approval record `kind: plan`, task `planning`, subject `248a2a4f…`, revision 1, decision `approved`, actor `human`, at `2026-12-21T04:34:55.52374Z`; event seq 12 `approval` `approved` at `04:34:55.523751Z`                                                                                                                                                                                                                                                                                                  |
| Provider execution and artifact       | Task `implementation` started seq 14 at `04:34:55.553955Z`; artifact `implementation-notes.md` revision 1 attempt 1 digest `e31f8b0e…`, created `2026-12-21T04:36:22.868148Z`; `verification` `verify-module` passed seq 15 at `04:36:22.768357Z`; task approval requested seq 16 at `04:36:22.883368Z`, approved seq 17 at `04:37:02.208535Z` (subject `52a846d4…`), task completed seq 18 at `04:37:02.379923Z`                                                                                              |
| Downstream execution and verification | Task `testing` `testing-notes.md` digest `780384bc…` created `04:39:48.998018Z` with `verification` passed seq 20; task `documentation` `documentation-notes.md` digest `4779e84a…` created `04:40:41.021347Z` with `verification` passed seq 23                                                                                                                                                                                                                                                               |
| Review outcome                        | Tasks `review-correctness` and `review-security` started seq 25/26 at `04:40:41.102851Z`/`04:40:41.110891Z`; stopped seq 27 and resumed seq 28; artifacts `review-correctness.md` digest `7c48c323…` and `security-review.md` digest `692fb3c2…` created `04:42:23.863002Z`/`04:42:23.914341Z`; task completions `APPROVED` seq 31/32 at `04:42:23.881006Z`/`04:42:23.930123Z`                                                                                                                                 |
| Git checkpoint                        | Sanitized `execution-records.json` does not include workspace Git checkpoint commit IDs. The engine creates checkpoints with `Workspace.Checkpoint` in `processMutatingResult`/`finalizeApproved`; approval subject `52a846d4…` binds the implementation staged diff and `7834430f…` binds the cumulative release diff. Checkpoint commits remain local under gitignored `var/workspaces/<id>.git`; this field is documented as unavailable in the submitted evidence.                                         |
| Human release approval                | Task `release` attempt 2 artifacts `release-readiness.json` digest `642371a7…` and `release-summary.md` digest `e993d7a7…` created `2026-12-21T04:54:10.981713Z`/`04:54:10.986365Z`; approval record `kind: release`, task `release`, subject `7834430f…`, revision 1, decision `approved`, actor `human`, at `2026-12-21T04:55:37.761507Z`; events seq 41 requested `04:54:11.015279Z`, seq 43 approved `04:55:37.761521Z`, seq 44 `READY` `04:55:37.774288Z`, seq 45 `workflow_completed` `04:55:37.784051Z` |
| Approved application                  | `applied` record: workflow `20261221-042225-638d16a7`, `diff_hash` `7834430f…` (same as release subject), `plan_revision: 1`, `source_fingerprint` `59f140cd…`, `approval_at` `2026-12-21T04:55:37.761507Z`, `applied_at` `2026-12-21T04:58:00.132468Z`; `apply` uses `git apply` and does not create a commit                                                                                                                                                                                                 |

Full artifact digests copied from the sanitized record: `requirements.md`
`c25b0b77d58f7cbd30f916500603c691f002187489356694c98e80443c860a64`;
`design.md` `fb96f75b452f3def18e3581ecfc818a0a6feebba231a521de03c99dc1d3e9e4d`;
`task-plan.md` `d5d1dc90920468499d6d0deddb0e6fe27205abe2a3057d0b1222edbd879716ae`;
`implementation-notes.md` `e31f8b0edbb8630147b27d31551e1b94d6e61c3017d854eb43e411f8d870eb14`;
`testing-notes.md` `780384bcf05718b49861682aa40610b0c12c9e181d736e238b09333dc8afb0cf`;
`documentation-notes.md` `4779e84aae7630254a685fa24988b4c23427080ce92eb8bbf0c32f38a85808cf`;
`review-correctness.md` `7c48c32372ace34dd54aa99e376e747731036b53ec238bf041f2b9a1f90b3009`;
`security-review.md` `692fb3c20f26390982a7cc5f0d86355e6ede2ef775e98920d480cb5534c111c0`;
`release-readiness.json` `642371a7649320947f4d40aa571b533d47d57e7a6d786d33778e0613233393e2`;
`release-summary.md` `e993d7a79bb4525c4f5cc5efcbc1aed057ea4f54c1d0b2325cb250088b40cac0`.

**Audit boundary:** local `state.json`, append-only `events.jsonl`, hashed
artifacts, approval records, and clarification records provide structured local
audit and traceability. They do not provide WORM storage, tamper-proof
compliance records, enterprise RBAC/SSO, or distributed immutability. The
sanitized export is intentionally allowlisted and omits raw prompts,
transcripts, provider stderr/stdout, approval tokens, workspace copies, and
Git checkpoint commit IDs.

### Production-quality output evidence

| Area                               | Evidence                                                                                                                                                                                                                                                                                                                                                                                                                  |
| ---------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Clean, maintainable implementation | Standard-library-only Go packages (`cmd/orchestrator`, `internal/{provider,state,workspace,skill,workflow}`), Java 21 `shortener` with constructor injection and immutable data where practical, no new dependencies, `go.mod` pinned, Gradle Wrapper; no placeholders or commented-out production code                                                                                                                   |
| API contract and OpenAPI           | `shortener/openapi.yaml` defines create/redirect/HEAD/stats endpoints and error responses; `shortener/README.md` documents usage and storage/expiration behavior; PRD §3.5 records verified behavior                                                                                                                                                                                                                      |
| Unit and integration testing       | 149 JUnit 5 tests across `ShortenerApplicationTests`, `LinkApiTest`, `LinkStoreTest`, and `LinkExpirationTest` (0 failures/errors/skips); 68 top-level Go tests across orchestrator packages with `-race`; 71 setup-script assertions in `scripts/install-skills.test.sh`                                                                                                                                                 |
| Concurrent request handling        | `LinkApiTest.concurrentCreatesAndRedirectsLoseNothing`, `concurrentCreatesOfOneAliasHaveOneWinner`, `concurrentAliasAndGeneratedCreatesLoseNothing`; `LinkStoreTest.concurrentCreatesAndClicksLoseNothing`, `concurrentAliasAndGeneratedCreatesOverwriteNothing`; `LinkExpirationTest.concurrentLiveClicksAreAllCounted`, `clicksRacingTheExpiryCountOnlyLiveAccesses`                                                    |
| Persistence reliability            | `LinkStore` atomic temp-file-and-move writes and strict loading; `LinkStoreTest.reloadPreservesAllFields`, `corruptStoreFailsToLoadAndIsNotOverwritten`, `failedWriteChangesNothingAndLaterWritesSucceed`; `LinkApiTest.stateSurvivesApplicationRestart`, `corruptStoreFailsStartupAndIsNotOverwritten`, `failedWritesReturn500AndKeepPreviousState`; `LinkExpirationTest.legacyLinksNeverExpireAndAreNotRewrittenOnLoad` |
| Error handling                     | HTTP 400/404/409/410/500 coverage in `LinkApiTest` (`invalidRequestsAreRejectedAndStoreNothing`, `unknownCodesAreNotFoundAndChangeNothing`, `takenAliasOrCodeIsConflictAndChangesNothing`, `failedWritesReturn500AndKeepPreviousState`) and `LinkExpirationTest.expiredLinkIsGoneAndNothingIsWritten`; orchestrator strict result/error classification and rollback tests                                                 |
| Regression protection              | Deterministic Go tests run under `-race`; 149 Java tests with JaCoCo coverage; scenario outputs verified through `make verify`; new upstream-replan regression test added without weakening existing assertions or budgets                                                                                                                                                                                                |
| Static analysis                    | `go vet ./...` in `make verify-module MODULE=orchestrator`; SpotBugs main/test reports contain 0 `BugInstance` findings; JaCoCo report generated; no suppressions or disabled findings                                                                                                                                                                                                                                    |
| Formatting checks                  | `GO_LINT` requires `gofmt -l` to be empty; Gradle `:shortener:spotlessCheck` runs in `make verify`; `make format`/`make lint` provide the corresponding developer workflow                                                                                                                                                                                                                                                |
| Build reproducibility              | Root Makefile, Gradle Wrapper, pinned Go toolchain, CI workflow `.github/workflows/ci.yml`, deterministic tests without network/credentials, setup script fixture tests, and fresh-clone verification                                                                                                                                                                                                                     |
| Supporting documentation           | `README.md`, `orchestrator/README.md`, `shortener/README.md`, `shortener/openapi.yaml`, `docs/PRD.md`, `docs/PLAN.md`, `docs/DECISIONS.md`, `docs/ASSESSMENT.md`, `docs/GRADER-NOTE.md`, `.agents/skills/`                                                                                                                                                                                                                |

**Production-quality engineering practices versus production-ready deployment:**
the evidence supports maintainable code, contracts, tests, deterministic
verification, static analysis, formatting, atomic local persistence, documented
error behavior, and reproducible builds. It does not claim production-ready
deployment: the shortener has no authentication, rate limiting, request-body
limit, distributed store, horizontal scaling, CDN/WAF, or operational
deployment infrastructure; real provider execution/sandbox verification is
macOS-only and nondeterministic; the orchestrator is a local single-writer
prototype without distributed locking, RBAC/SSO, WORM auditing, or a dashboard.
Those exclusions and accepted limitations remain as documented in `README.md`
and `docs/PRD.md` §4.

### Reliability metric definitions and limitations

Metrics are computed only from recorded events by
`state.ComputeMetrics` (`orchestrator/internal/state/metrics.go`) and exposed by
`orchestrator metrics`; the definitions in `docs/PLAN.md` §5 and the historical
values in `docs/evidence/execution-records.json` are preserved without
rewriting:

- **Workflow success rate:** completed terminal workflows divided by terminal
  (`completed + failed`) workflows; `N/A` when none terminal. Historical value:
  `3/7 = 0.428571`. Stopped/superseded nonterminal workflows are not in the
  terminal denominator; historical failed workflows remain included.
- **Task success rate:** final task outcome per task key: completed final
  outcomes divided by completed plus failed final outcomes. Historical value:
  `48/51 = 0.941176`. Later outcomes replace earlier outcomes for the same task
  key, and historical failed tasks remain counted.
- **Retry frequency:** terminal workflows containing at least one `retry` event
  divided by terminal workflows, with raw retry event count reported separately.
  Historical value: `6/7 = 0.857143` (25 retry events).
- **Fallback frequency:** terminal workflows containing at least one `fallback`
  event divided by terminal workflows, with raw fallback event count reported
  separately. Historical value: `4/7 = 0.571429` (20 fallback events).
- **Rollback frequency:** terminal workflows containing at least one `rollback`
  event divided by terminal workflows, with raw rollback event count reported
  separately. Historical value: `4/7 = 0.571429` (7 rollback events).
- **MTTR:** mean elapsed time from the first `recovery_started` event to its
  matching `recovery_completed` event for successful recoveries, using retained
  `recovery_id` values; unrecovered recoveries are reported separately and
  excluded from MTTR. Historical value: `1587.87 s` over 18 recovered
  recoveries, with 27 unrecovered recoveries; historical pre-fix recovery IDs
  contribute to the unrecovered count.
- **End-to-end latency:** mean elapsed time from workflow start to terminal
  completion/failure, including human approval wait time; nonterminal workflows
  are excluded. Historical value: `4757.53 s` over 7 terminal workflows.
- **Origin separation:** task attempts are separated into `REAL_PROVIDER`,
  `MOCK`, and `CONTROLLED_FAULT` and deduplicated by `(task, plan revision,
attempt)`; historical values are `REAL_PROVIDER` 102, `CONTROLLED_FAULT` 5,
  with 2 controlled-fault workflows. Deterministic mock tests run in Go memory
  and are not counted as workflow executions. Historical metrics are not a
  successful-only benchmark and retain documented pre-fix accounting
  limitations.

### Confirmed gaps and corrective changes

- **No mandatory implementation gap required a production-code change.** The
  engine already contained the upstream-digest replanning path, fresh
  revision-bound approval checks, revised-plan validation, and replan limit.
- **Regression coverage gap corrected:** the existing
  `TestClarificationDuringImplementationReplansUpstream` covered the basic
  digest-change behavior but not the full governance sequence. Added
  `TestUpstreamArtifactChangeReplansWithGovernance` in
  `orchestrator/internal/workflow/engine_test.go` with two deterministic
  subtests covering fresh approval blocking downstream work, revised graph
  execution, prior artifact/approval/audit lineage, and the bounded replan
  limit. No historical scenario evidence, budgets, security policy, provider
  configuration, dependency version, or application behavior was changed.
- **Remaining qualified limitations:** local JSON/JSONL audit is not WORM,
  tamper-proof, RBAC, or distributed immutable storage; Git checkpoint commit
  IDs are absent from sanitized evidence; upstream-digest replanning has
  deterministic verification but no applied scenario execution and currently
  requires a seed-task rerun (requirements via downstream clarification);
  compliance controls are prototype governance rather than certification;
  sandbox/provider boundaries, macOS-only real execution, provider
  nondeterminism, shortener forward-only/retention/no-auth limitations, and
  historical metric caveats remain as documented above and in `docs/PRD.md`
  §4.

### Actual final verification results

On the evidence-closure candidate branch (same application code as the frozen
baseline; only the regression test and documentation changed):

- `make setup` — exit 0; repository-local hooks installed and eight Claude skill
  symlinks installed/verified.
- `make verify-skills` — exit 0; `Claude skill symlinks verified (8 skills).`
- `make verify` — exit 0; setup script tests 71 passed, 0 failed; Go orchestrator
  `gofmt`/`go vet`, `go test -race ./...`, coverage, and build passed; Go
  statement coverage 64.4%; 68 top-level Go test functions; Java shortener
  Gradle `clean build` with 149 tests, 0 failures/errors/skips, Spotless,
  SpotBugs main/test 0 `BugInstance` findings, JaCoCo report, and bootJar
  passed; `TestUpstreamArtifactChangeReplansWithGovernance` passed with both
  subtests.
- `git diff --check` — clean.
- Fresh-clone verification of the final candidate commit was performed in a
  temporary directory with `make setup` and `make verify`; both exited 0 with
  the same gates and test results, and the temporary directory was removed.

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

The historical post-EGM verification is preserved below. The final
evidence-closure candidate verification (including the added upstream-replan
regression test) is recorded in [Actual final verification results](#actual-final-verification-results) within the [Critical Differentiator section](#critical-differentiator--workflow-orchestration-requirement-coverage).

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
  source assessment repository. The destination submission repository preserves
  the original `planning` and `implementation` commits and includes the
  setup-improvement and evidence-closure commits on its submission history
  (see [Submission Verification](#submission-verification) and [Critical Differentiator section](#critical-differentiator--workflow-orchestration-requirement-coverage)).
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
  same gates and results, proving the destination is self-contained. This was
  the historical two-commit baseline; the current baseline setup is `make setup`
  (hooks plus skill-symlink installation/validation) and `make verify` includes
  `verify-skills` and setup-script tests. Final evidence-closure fresh-clone
  verification is recorded in [Actual final verification results](#actual-final-verification-results).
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
