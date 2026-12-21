# Zyp Assessment — Note to the Grader

## 1. Assessment approach

The objective of this assessment was to demonstrate a working agentic software engineering workflow capable of delivering a functional application through the complete software development lifecycle.

I prioritized simplicity, correctness, reliability, controlled agent autonomy, security controls, human oversight, deterministic verification, reproducibility, and traceability over feature count.

The submission consists of two independently buildable applications:

- **Orchestrator (Go):** A lightweight, governed agentic workflow engine.
- **Zyp (Java 21 / Spring Boot):** A URL shortener developed incrementally through three agentic workflow scenarios.

The goal was to deliver a working, well-tested prototype rather than an enterprise-ready production platform.

## 2. Agentic orchestrator

### What was implemented and why

| Capability                                                   | Engineering rationale                                                                    |
| ------------------------------------------------------------ | ---------------------------------------------------------------------------------------- |
| Go standard-library implementation and single CLI executable | Minimize external dependencies, deployment complexity, and operational overhead.         |
| Dependency-aware task scheduling                             | Execute tasks in the correct order and parallelize independent work.                     |
| Bounded parallel execution                                   | Demonstrate concurrency while controlling resource consumption.                          |
| Serialized write operations                                  | Prevent concurrent mutating tasks from making conflicting workspace changes.             |
| Eight reusable lifecycle skills                              | Establish consistent engineering practices across providers and workflow stages.         |
| Structured agent responses                                   | Make agent results machine-readable and deterministically verifiable.                    |
| Claude Code delegation                                       | Reuse established reasoning, tool invocation, and code-editing capabilities.             |
| Claude Sonnet primary and DeepSeek fallback                  | Provide agentic execution and demonstrate resilience against eligible provider failures. |
| Deterministic mock provider                                  | Support repeatable tests without network access, credentials, or provider costs.         |
| Human approval checkpoints                                   | Retain human authority over design, task plans, high-impact changes, and release.        |
| Clarification checkpoints                                    | Prevent agents from silently interpreting material ambiguities.                          |
| Engine-owned verification gates                              | Prevent agents from certifying their own work.                                           |
| Git-backed workspace copies                                  | Protect the original repository and support controlled application of changes.           |
| Checkpoints and rollback                                     | Recover from failed or rejected changes.                                                 |
| Bounded retries                                              | Recover from eligible failures without uncontrolled execution loops.                     |
| Dynamic replanning                                           | Adapt to changed requirements and review findings while preserving governance.           |
| Safe stop and resume                                         | Preserve progress and recover a consistent execution state.                              |
| Persistent workflow state and audit events                   | Support execution traceability, recovery, and reliability metrics.                       |
| Independent review                                           | Reduce same-context review bias and identify implementation risks.                       |
| Provider preflight and tool restrictions                     | Check execution restrictions before allowing real-provider execution.                    |

### Architectural principle

A fundamental design decision was to separate **probabilistic agent behavior from deterministic workflow control**.

Agents perform reasoning, design, implementation, documentation, and review. The Go orchestration engine controls scheduling, policy enforcement, approvals, verification, state transitions, and recovery. Humans retain authority over material decisions.

```mermaid
flowchart TD
    H[Human operator] <-->|Requirements, clarifications, approvals| O[Deterministic Go orchestrator]
    O -->|Bounded task delegation| P[Claude Code: Claude Sonnet]
    O -->|Eligible provider failure| F[Claude Code: DeepSeek via Ollama]
    P -->|Structured results| O
    F -->|Structured results| O
    O <-->|State, events, metrics| S[Local JSON and JSONL]
    P --> W[Git-backed workspace]
    F --> W
    O -->|Verify, checkpoint, rollback, approved apply| W
```

### Requirement 4 — workflow orchestration and evidence boundary

- **How Requirement 4 is satisfied:** the deterministic Go engine owns an
  explicit, validated dependency graph; entry/exit gates; sequential mutating
  execution; bounded parallel read-only batches with dependency joins; persistent
  atomic state and append-only events; cross-stage artifact context and lineage;
  human approvals/clarifications bound to workflow, kind, task, revision, subject
  hash, and per-checkpoint token; bounded retries; eligible provider fallback;
  Git checkpoints and rollback; safe stop/resume; protected-path, write-scope,
  secret, read-only, source-fingerprint, sandbox, and provider restrictions;
  event-derived reliability metrics; and bounded dynamic replanning. Scenarios
  A/B/C exercise the lifecycle, parallelism, approvals, clarifications, retries,
  fallback, rollback, replanning, and stop/resume; the clause-by-clause matrix and
  references are in `docs/ASSESSMENT.md` under **Critical Differentiator —
  Workflow Orchestration Requirement Coverage**.
- **Upstream-change replanning verification:** `finishTask` compares a rerun
  seed task's artifact digest with `State.PlanUpstream` and calls `triggerReplan`
  independently of a review returning `CHANGES_REQUIRED`;
  `completePendingClarification` reruns `requirements` after a downstream
  clarification. Deterministic tests `TestClarificationDuringImplementationReplansUpstream`
  and `TestUpstreamArtifactChangeReplansWithGovernance` (subtests covering fresh
  approval, blocked downstream work, revised graph execution, preserved lineage,
  and the two-revision limit) pass; `TestReviewReplanAndLimit` provides the
  review-driven contrast. Replanning validates the revised graph, invalidates
  revision-1 approvals/tokens, requires fresh plan approval, keeps prior
  artifacts/decisions/events, and is bounded at two plan revisions. Limitation:
  the current trigger requires an upstream seed task rerun (currently
  `requirements` via clarification); there is no external artifact-replacement
  watcher or API, and no applied scenario exercises an upstream-digest replan.
- **Local audit traceability vs enterprise immutable auditing:** atomic
  `state.json`, append-only fsynced `events.jsonl`, hashed artifacts, approval
  records, and clarification records provide local structured audit and
  traceability. They are not WORM storage, tamper-proof compliance records,
  enterprise RBAC/SSO, or distributed immutability; the sanitized evidence export
  intentionally omits raw prompts/transcripts, tokens, provider output, workspace
  copies, and Git checkpoint commit IDs. No database, cryptographic audit
  infrastructure, or external compliance platform was added.
- **Production-quality engineering vs production-ready deployment:** the
  engineering evidence includes maintainable Go/Java code, OpenAPI and usage
  documentation, 149 JUnit 5 tests, 68 deterministic Go tests with race
  detection, 71 setup-script assertions, concurrent/persistence/error tests,
  SpotBugs (0 findings), Spotless/gofmt/go vet, JaCoCo, and reproducible
  Makefile/Gradle Wrapper builds. This is not production-ready deployment: the
  shortener has no authentication, rate/body limits, distributed persistence,
  horizontal scaling, CDN/WAF, or deployment infrastructure; the orchestrator is
  a local single-writer prototype without distributed locking, RBAC/SSO, WORM
  auditing, or a dashboard. Real-provider execution is nondeterministic,
  quota-dependent, and macOS-only for sandboxed verification.
- **Remaining material limitations:** local single-writer state and audit
  (gitignored `var/`); Git checkpoint commit IDs absent from sanitized evidence;
  upstream replanning verified deterministically rather than by an applied
  scenario; prototype compliance controls without certification; deprecated
  allow-by-default macOS `sandbox-exec` with post-apply code unsandboxed;
  forward-only shortener store with permanent expired-record retention and
  wall-clock expiry; and historical metric accounting caveats preserved without
  rewriting records.

### What was intentionally excluded

| Deferred capability                                    | Reason for exclusion                                                                               |
| ------------------------------------------------------ | -------------------------------------------------------------------------------------------------- |
| Web dashboard and HTTP management API                  | A CLI satisfies the assessment requirements with a smaller operational and security surface.       |
| Distributed workflow execution                         | Local bounded parallelism is sufficient to demonstrate dependencies, concurrency, and recovery.    |
| Database-backed workflow state                         | Local JSON and JSONL provide sufficient persistence and traceability for the prototype.            |
| Message brokers and event-streaming infrastructure     | In-process scheduling avoids unnecessary infrastructure and additional failure modes.              |
| Custom LLM conversation engine or coding-agent harness | Claude Code already provides reasoning, code editing, and tool execution.                          |
| Claude Agent Teams runtime integration                 | Scheduling and governance remain under deterministic engine control.                               |
| Enterprise RBAC, SSO, and remote approvals             | The prototype operates within a local, single-operator trust model.                                |
| Plugin or workflow framework                           | Avoid speculative extensibility without concrete requirements.                                     |
| Embedded EGM runtime                                   | Independent review can remain external without introducing runtime coupling.                       |
| Microservices                                          | Additional services would increase deployment complexity without improving the core demonstration. |
| Kubernetes and production deployment infrastructure    | Production-scale deployment is outside the selected scope.                                         |
| Distributed telemetry platform                         | Local execution events provide sufficient evidence and reliability metrics.                        |

### Accepted limitations

The orchestrator is a local prototype rather than a production-grade distributed execution platform.

- Workflow persistence uses local, single-writer storage. Audit records are not tamper-proof compliance records.
- Workspace copies are not operating-system security boundaries.
- Real-provider execution and sandboxed verification currently depend on macOS.
- The verification sandbox uses the deprecated macOS `sandbox-exec` mechanism with an allow-by-default profile and targeted denials. Agent file confinement relies on provider tool restrictions and preflight checks, not complete OS isolation. After approved apply, reviewed code runs outside this sandbox.
- Provider execution remains nondeterministic and subject to availability and quota constraints.
- Replanning can require repeated work and fresh approvals.
- The initial nonbinding target of 1,500–2,500 production Go lines was exceeded. The final implementation is approximately 7,763 production Go lines because the approved governance, security, recovery, and observability requirements required additional implementation.

These limitations are documented rather than presented as resolved production concerns.

## 3. URL shortener — Zyp

### What was implemented and why

| Capability                               | Engineering rationale                                                                   |
| ---------------------------------------- | --------------------------------------------------------------------------------------- |
| Java 21 and Spring Boot                  | Provide a maintainable application foundation with established engineering conventions. |
| REST API                                 | Provide a clear contract for link creation and statistics.                              |
| Short-code generation and HTTP redirects | Deliver the core URL shortening functionality.                                          |
| URL and alias validation                 | Reject invalid or unsupported input.                                                    |
| Collision detection and retry            | Maintain unique short-code mappings.                                                    |
| Custom aliases                           | Demonstrate a practical brownfield enhancement.                                         |
| Persistent JSON storage                  | Demonstrate restart durability without external database infrastructure.                |
| Atomic persistence                       | Reduce the risk of partial writes and data corruption.                                  |
| Concurrent request handling              | Prevent duplicate codes and lost click counts.                                          |
| Click analytics                          | Demonstrate reliable state updates during redirects.                                    |
| Configurable expiration                  | Demonstrate clarification and implementation of ambiguous requirements.                 |
| Legacy record compatibility              | Preserve existing links when introducing expiration.                                    |
| HTTP error handling                      | Provide predictable failure behavior.                                                   |
| Injectable clock                         | Support deterministic testing of time-dependent behavior.                               |
| OpenAPI specification                    | Document the application contract.                                                      |
| Automated testing                        | Establish confidence in correctness and regression protection.                          |
| Static analysis and formatting           | Maintain consistent code quality.                                                       |

### Scenario-driven development

The URL shortener was developed through three scenarios rather than implemented entirely in one coding session.

1. **Scenario A — Greenfield:** Build the core URL shortener from a minimal Spring Boot foundation. Demonstrates requirements analysis, architecture, planning, implementation, testing, review, and release.
2. **Scenario B — Brownfield:** Analyze existing code, correct a defect, and introduce custom aliases. Demonstrates impact analysis, regression protection, retry, rollback, fallback, and replanning.
3. **Scenario C — Ambiguous requirements:** Resolve unclear expiration requirements through human clarification before implementation. Demonstrates controlled autonomy, requirement refinement, compatibility decisions, real provider fallback, and safe stop/resume.

This incremental approach demonstrates the orchestrator's ability to support different stages of a real software engineering lifecycle.

### What was intentionally excluded or deferred

| Deferred capability                             | Reason for exclusion                                                                                 |
| ----------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| PostgreSQL or MySQL                             | Local file-based persistence meets the prototype's durability requirements.                          |
| Redis and distributed caching                   | No measured performance requirement justifies introducing a caching layer.                           |
| Kafka or asynchronous analytics                 | Synchronous click tracking keeps consistency and failure handling straightforward.                   |
| Distributed ID generation                       | Local collision handling is sufficient for a single application instance.                            |
| Authentication and authorization                | User identity management is outside the selected application scope.                                  |
| Multi-tenancy                                   | No tenant isolation requirement was established.                                                     |
| Rate limiting and request-body limits           | Deferred production abuse-prevention controls.                                                       |
| Malicious URL reputation scanning               | Further production hardening would require additional security services and operating policies.      |
| Per-link expiration settings and unlimited mode | A service-wide expiration policy satisfies the clarified requirements.                               |
| Scheduled expiration cleanup                    | Retaining expired records preserves historical analytics and prevents unexpected alias reuse.        |
| Custom domains                                  | Not required to demonstrate core shortening functionality.                                           |
| Advanced analytics dashboard                    | Basic click statistics satisfy the selected analytics scope.                                         |
| Geographic and device analytics                 | Additional privacy, storage, and processing requirements are outside the selected scope.             |
| Horizontal scaling                              | The prototype uses a single-instance persistence model.                                              |
| CDN and edge caching                            | Production traffic optimization is outside the assessment scope.                                     |
| Production deployment infrastructure            | The focus is demonstrating the engineering workflow rather than operating an internet-scale service. |

### Accepted limitations

- The JSON store is not intended for unlimited growth or distributed access.
- Expired records are retained indefinitely; expired short codes and aliases remain reserved.
- Expiration depends on the system wall clock; backward clock movement can revive an expired link.
- The upgraded persistence format is forward-only after new expiration fields are written. Downgrading requires restoring an older compatible store backup.
- Anonymous aliases are first-come, first-served and can be squatted.
- Additional access-control and abuse-prevention mechanisms are required before public production deployment.

## 4. Engineering practices

| Practice                                     | Purpose                                                                             |
| -------------------------------------------- | ----------------------------------------------------------------------------------- |
| Independent application builds               | Avoid unnecessary coupling between the orchestration engine and target application. |
| Root Makefile                                | Provide a consistent interface across Go and Java toolchains.                       |
| Git hooks                                    | Detect staged whitespace/conflict-marker issues and run verification before push.   |
| Canonical `AGENTS.md`                        | Maintain a single authoritative source of agent instructions.                       |
| Claude skill symlinks                        | Expose eight canonical lifecycle skills without duplicating their definitions.      |
| Requirements traceability                    | Connect implementation and verification evidence to assessment requirements.        |
| Architecture decision records                | Preserve design decisions, rationale, and consequences.                             |
| CI workflow                                  | Provide repeatable automated verification.                                          |
| Sanitized execution evidence                 | Demonstrate workflow behavior without exposing credentials or private runtime data. |
| Fresh-clone verification                     | Demonstrate that the submitted repository is self-contained and reproducible.       |
| Separate planning and implementation commits | Preserve the distinction between approved design and executed implementation.       |

## 5. Verification and results

The following results are recorded in the assessment report for the frozen submission baseline.

| Verification metric                      | Result                                      |
| ---------------------------------------- | ------------------------------------------- |
| Java tests                               | 149 passed; zero failures, errors, or skips |
| Java line coverage                       | 99.0%                                       |
| Java branch coverage                     | 98.9%                                       |
| SpotBugs findings                        | 0                                           |
| Go top-level test functions              | 67                                          |
| Go statement coverage                    | 64.3%                                       |
| Go race detection                        | Passed                                      |
| `make verify`                            | Passed                                      |
| Fresh-clone verification                 | Passed                                      |
| Claude skill symlinks                    | 8 of 8 validated                            |
| Markdown link validation                 | No broken links                             |
| Sensitive-content inspection             | Passed                                      |
| Maximum observed parallel task execution | 2 concurrent tasks                          |

Real-provider executions, deterministic mocks, and controlled fault injections are identified separately in the assessment evidence. Historical verification results are distinguished from checks rerun during final submission.

Live-provider scenarios, preflight, provider smoke tests, and opt-in sandbox integration were not rerun during the migration to the final submission repository; prior results are documented. The separate optional Scenario B out-of-scope fault workflow was not executed. EGM review used document-reviewer agents against the implementation rather than a native code-review lifecycle. Historical metrics retain documented pre-fix accounting artifacts.

The final evidence-closure candidate re-ran `make setup`, `make verify-skills`,
and `make verify` (exit 0): 71 setup-script assertions passed; 68 top-level Go
test functions passed with race detection and 64.4% statement coverage; 149
JUnit 5 tests passed with 0 failures/errors/skips; SpotBugs reported 0 findings;
Spotless, gofmt, go vet, JaCoCo, and bootJar passed; the new
`TestUpstreamArtifactChangeReplansWithGovernance` passed both subtests. A fresh
clone of the candidate commit also passed `make setup` and `make verify`. The
historical scenario evidence was not modified; see `docs/ASSESSMENT.md` for the
Requirement 4 clause matrix, lineage, and limitations.

All shortener business functionality was produced by provider workflows and applied after release approval. Later orchestrator security/reliability fixes and final documentation reconciliation were made by the supervising coding agent and are not presented as scenario provider executions.

## 6. Conclusion

The objective was to demonstrate engineering judgment, not simply maximize the number of implemented features.

Every additional component introduces implementation complexity, maintenance costs, security considerations, and potential failure modes. Where simpler mechanisms satisfy requirements, those mechanisms were preferred.

The assessment demonstrates the ability to:

- Translate requirements into an executable engineering plan.
- Decompose work into dependency-aware tasks.
- Coordinate multiple agent executions.
- Maintain deterministic control over probabilistic agents.
- Resolve ambiguities through human involvement.
- Recover from failures without bypassing governance.
- Independently review and verify generated changes.
- Deliver working and reproducible software.
- Communicate architectural decisions and accepted limitations transparently.

Deferred capabilities represent potential future enhancements rather than claims of existing functionality.

## 7. Supporting documentation

Paths below are relative to the submission repository root.

| Document                               | Purpose                                                |
| -------------------------------------- | ------------------------------------------------------ |
| `README.md`                            | Project overview, setup, and execution instructions    |
| `docs/PRD.md`                          | Requirements, architecture, and scope                  |
| `docs/PLAN.md`                         | Implementation plan and requirements traceability      |
| `docs/DECISIONS.md`                    | Architectural decisions and rationale                  |
| `docs/ASSESSMENT.md`                   | Final engineering assessment and verification evidence |
| `docs/evidence/plans.md`               | Generated task plans                                   |
| `docs/evidence/execution-records.json` | Sanitized workflow execution records                   |
| `orchestrator/README.md`               | Orchestrator documentation                             |
| `shortener/README.md`                  | URL shortener documentation                            |
| `shortener/openapi.yaml`               | API contract                                           |

## 8. Submission baseline and setup

- Repository: [imhttran/url-zyp](https://github.com/imhttran/url-zyp) (private).
- Planning commit: `2c93c7866bcbb081f6ef473557161d3b1ad401fb`.
- Implementation commit: `1ee9ad300f0246561ae955b336de47ebcbca7be1`.
- Setup improvements commit: `866dcba070b8ac9a0b8f3c2eb9bc6068e172a6d4` (`chore: simplify submission setup and Claude skill installation`).
- Skill validation fix commit: `157ff1fe3935105da756f965e3123fba6bf19947` (`fix: validate canonical skill frontmatter in setup checks`).

Current setup from the repository root:

```sh
make setup
make verify
```

`make setup` runs `make install-hooks`, `make install-skills`, and `make verify-skills`
in order and stops on the first failure. It performs only repository-local setup and
requires no network access, provider credentials, or global configuration changes.

- `make install-hooks` sets repository-local `core.hooksPath=.githooks`.
- `make install-skills` validates the canonical skills and creates missing
  `.claude/skills/<name>` relative symlinks (`../../.agents/skills/<name>`) without
  overwriting conflicting files, directories, or incorrect symlinks.
- `make verify-skills` is read-only and validates the canonical skill directories,
  nonempty `CONTRACT.md`, valid skill frontmatter (`name` matching the directory,
  non-empty `description`) and a non-empty body, the eight relative Claude symlinks,
  and `CLAUDE.md`'s reference to `AGENTS.md`.
- `make verify` includes `verify-skills` and the setup script tests in addition to
  the existing Go and Java application gates.

The submission baseline includes eight tracked, relative Claude skill symlinks pointing
to the canonical directories under `.agents/skills/`. The setup improvements do not
change orchestrator or shortener application behavior, dependency or toolchain
versions, approval or security boundaries, or historical scenario evidence.
