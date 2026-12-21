# assessment

A lightweight agentic software engineering orchestrator (Go) and the URL shortener
(Java 21 / Spring Boot) it is demonstrated against.

**Current status: planning approved; implementation not started.** The previous
business implementations were removed. Minimal Go and Java application foundations,
build/quality tooling, lifecycle skills, and planning documents remain. Implementation
requires separate, explicit human approval; see [docs/PLAN.md](docs/PLAN.md).

## Objective

Build a working prototype that transforms a requirement into a reviewable engineering
outcome using an agentic execution model. The prototype demonstrates requirement
understanding, task decomposition, multi-step non-linear execution, controlled autonomy,
validation, and reviewable artifacts across the SDLC. The target application is a URL
shortener built from scratch with core APIs, analytics, and reliability features. Three
scenarios cover greenfield development, brownfield enhancement, and an ambiguous
requirement.

Deterministic code owns scheduling, state transitions, approvals, retry budgets, policy
checks, verification, audit events, and metrics. Coding agents only reason, design, plan,
implement, and review.

## Architecture overview (planned)

- One Go standard-library executable with one cohesive workflow engine and explicit task
  dependency graphs. No workflow framework, database, message broker, microservice,
  dashboard, or plugin system; port 8081 is unused unless an HTTP interface is later
  justified.
- Local JSON workflow state and JSONL execution events under gitignored `var/`; artifacts
  and metrics are derived from recorded execution data. No separate reporting subsystem.
- Git-backed isolated workspace copies under `var/` for agent changes, checkpoints,
  diffs, and rollback; the main working tree is not modified by agent tasks.
- Simple human approval and clarification checkpoints in the CLI operator interface;
  approvals bind to a subject hash and plan revision, and agents cannot approve their own
  work.
- Shared Markdown lifecycle skills in `.agents/skills/` with Claude-compatible relative
  symlinks in `.claude/skills/`; `CLAUDE.md` imports `AGENTS.md`.
- One common Claude Code CLI provider harness: primary Claude Sonnet
  (`claude --model sonnet`, native subscription), fallback Claude through Ollama
  (`ollama launch claude --model deepseek-v4.1-flash:1214-cloud`, existing Ollama
  authentication), and a deterministic mock provider for tests. Model names are
  configurable; no Anthropic API key or Codex CLI is required; global configuration is
  not modified.
- External independent review is optional (EGM or another fresh-context reviewer) and is
  not an orchestration runtime dependency.

The two applications are independent and share no compile-time dependency. The root
Gradle project only holds shared Java build configuration for `shortener`.

## Applications (current foundation)

- **`orchestrator`** (Go standard library, module `assessment/orchestrator`): currently a
  minimal Go module and application entry point. Planned responsibilities: lifecycle
  workflow execution, local state/audit, human approvals/clarifications, policy and
  deterministic verification gates, bounded retries and fallback, rollback, safe
  stop/resume, controlled replanning, metrics, workspace management, and provider
  execution.
- **`shortener`** (Java 21, Spring Boot 3.5, Gradle module `:shortener`, port 8082):
  currently a minimal Spring Boot application foundation and context test. Business
  functionality (URL creation, redirect, analytics, reliability features, tests, API
  schema, documentation) is built through the assessment scenarios after implementation
  approval. Spotless, SpotBugs, JUnit 5, and JaCoCo gate the build.

## Directory structure

```text
orchestrator/          Go module: cmd/orchestrator minimal entry point, go.mod
shortener/             Minimal Spring Boot application foundation (Gradle module :shortener)
.agents/skills/        Canonical lifecycle skills and CONTRACT.md
.claude/skills/        Relative symlinks to canonical skills
.githooks/             Repository-managed pre-commit and pre-push hooks
.github/workflows/     CI workflow for both modules
docs/                  Planning documents: PRD.md, PLAN.md, DECISIONS.md
Makefile               Primary command interface
AGENTS.md              Instructions for coding agents (CLAUDE.md imports it)
var/                   Future runtime state, workspaces, artifacts (gitignored; not present now)
```

## Prerequisites

- Go matching the toolchain pinned in `orchestrator/go.mod` (Go 1.27.4 locally)
- Java 21 (Gradle enforces the toolchain; `.java-version` pins jenv locally)
- GNU Make and Git
- The Gradle Wrapper (`./gradlew`); no system Gradle is required
- Planned for the implementation phase only: `claude` CLI (Claude Code) with an existing
  Claude subscription login and `ollama` with existing Ollama Cloud authentication for
  real-provider runs and optional smoke tests. No Anthropic API key or Codex CLI is
  required for the foundation or deterministic tests.

## Setup

```sh
make install-hooks   # once per clone: configure repository-local Git hooks
make help            # list targets
```

## Build, run, test, and verify

| Command                                   | Purpose                                                 |
| ----------------------------------------- | ------------------------------------------------------- |
| `make build`                              | Build the Go orchestrator foundation and Java shortener |
| `make run MODULE=orchestrator\|shortener` | Run one application (default `orchestrator`)            |
| `make test`                               | Run automated tests for both applications               |
| `make test-module MODULE=...`             | Run tests for one module                                |
| `make verify-module MODULE=...`           | Run every quality gate for one module                   |
| `make format` / `make lint`               | Apply / check gofmt, Spotless, `go vet`, SpotBugs       |
| `make coverage`                           | Go and JaCoCo coverage reports                          |
| `make verify`                             | Complete quality gates for both applications            |
| `make clean`                              | Remove build outputs (keeps `var/`)                     |

`make verify` passed for both minimal foundations after cleanup. Current `make run`
starts the minimal applications only; workflow orchestration and business endpoints are
not implemented yet. Test/verification commands and acceptance gates are planned in
[docs/PLAN.md](docs/PLAN.md).

## Configuration and provider setup (planned)

Provider integration is implemented after approval; the normative rules are in
[docs/PRD.md](docs/PRD.md) and [docs/DECISIONS.md](docs/DECISIONS.md).

- Primary: Claude Code with `claude --model sonnet` (configurable) using existing
  subscription authentication. Fallback: `ollama launch claude --model
deepseek-v4.1-flash:1214-cloud` (configurable) using existing Ollama authentication in
  an isolated temporary configuration that does not modify global `~/.ollama` or Claude
  settings. A deterministic mock provider is used only in tests/dry runs and is labeled
  mock/controlled.
- Shared harness: noninteractive structured JSON output, allowlisted provider
  environment, redacted output, bounded timeout/process-group cancellation, and
  read-only vs. sandboxed workspace-write tool settings. No Anthropic API key or Codex
  CLI is required.
- Provider smoke tests are planned as opt-in read-only checks (`RUN_PROVIDER_SMOKE=1`)
  for both profiles. No real implementation tasks are dispatched during planning.

## Demonstration (planned)

The scenarios are planned for the implementation phase and are not runnable yet:

- **Greenfield:** build the URL shortener core from the minimal Spring Boot foundation
  through the full lifecycle with deterministic verification.
- **Brownfield:** analyze the existing codebase and enhance the shortener with approval
  checkpoints, controlled retry/fallback/rollback, policy enforcement, and review-driven
  replanning.
- **Ambiguous:** resolve a blocking requirement ambiguity through a human clarification
  checkpoint, then implement and verify the clarified behavior with safe stop/resume.

Runtime results will be written under `var/` (gitignored). The single final engineering
summary is collected in `docs/ASSESSMENT.md` only after final verification from actual
results; it is not generated during planning.

## Documentation

- [PRD and architecture](docs/PRD.md): assessment requirements and planned architecture
- [Plan](docs/PLAN.md): cleanup baseline, implementation tasks, scenarios, verification,
  traceability, and human planning approval checkpoint (risks/limitations: PRD §4)
- [Decisions](docs/DECISIONS.md): architectural and planning decisions
- [AGENTS.md](AGENTS.md): authoritative instructions for coding agents (`CLAUDE.md`
  imports it as `@AGENTS.md`)
- `docs/ASSESSMENT.md`: final assessment report, written only after implementation and
  demonstrations are verified (not yet generated)
