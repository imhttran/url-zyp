# AGENTS.md

Single authoritative instruction source for all coding agents. `CLAUDE.md` contains only
`@AGENTS.md`. Requirements/architecture: [docs/PRD.md](docs/PRD.md). Tasks, traceability,
and verification: [docs/PLAN.md](docs/PLAN.md). Decisions: [docs/DECISIONS.md](docs/DECISIONS.md).
Git workflow: [docs/GIT-WORKFLOW.md](docs/GIT-WORKFLOW.md).
Setup/commands: [README.md](README.md). Do not duplicate their contents here.

If this repository is checked out inside a parent workspace that has its own `AGENTS.md`,
follow that file too; this file takes precedence for repository-specific rules.

## 1. Project overview and current phase

- Current phase: **implementation complete; scenarios demonstrated and final
  verification recorded** (see [docs/ASSESSMENT.md](docs/ASSESSMENT.md)).
- The approved plan in [docs/PLAN.md](docs/PLAN.md) is delivered. New work starts from a
  GitHub issue and follows [docs/GIT-WORKFLOW.md](docs/GIT-WORKFLOW.md).
- Governed workflows for new work run with standalone
  [Detent](https://github.com/imhttran/Detent), configured by [detent.json](detent.json)
  (see [README.md](README.md#running-workflows-with-detent)). The embedded `orchestrator/`
  is Detent's predecessor, kept as an assessment artifact: do not copy Detent code or
  features into it.
- `orchestrator/`: Go standard-library module (`assessment/orchestrator`), lightweight
  CLI orchestrator. Port 8081 only if an HTTP interface is later explicitly justified.
- `shortener/`: Java 21 / Spring Boot module (`:shortener`, port 8082); business
  functionality is built through the assessment scenarios.
- Modules remain independently buildable with no compile-time dependency; root Gradle
  configuration is shared Java configuration only.
- Deterministic code owns scheduling, state transitions, approvals, retry budgets, policy,
  verification, audit events, and metrics. Agents only reason, design, plan, implement,
  and review.
- Runtime state, workspaces, artifacts, and scenario results live under `var/`
  (gitignored) and are never committed. Keep the tree free of build outputs, IDE files,
  runtime state, and temporary artifacts.
- Providers: Claude Code primary (`claude --model sonnet`, configurable, existing
  subscription login), Ollama Claude fallback (`ollama launch claude --model
deepseek-v4.1-flash:1214-cloud`, configurable, existing Ollama authentication), and a
  deterministic mock for tests/dry runs. No Anthropic API key or Codex CLI is required;
  global Claude/Ollama configuration is not modified.

## 2. Go conventions

- Toolchain pinned in `orchestrator/go.mod`; standard library first; no third-party
  dependency without justification.
- Layout: `orchestrator/internal/<feature>` with tests beside code. Introduce
  abstractions only where they provide measurable value (for example deterministic
  testing or provider substitution).
- Format with `make format`; do not hand-format. Comments explain non-obvious intent only.
- Validate input at trust boundaries (CLI/operator input, agent JSON, process arguments)
  and fail with actionable errors. No unused code, commented-out code, or placeholders.

## 3. Java 21 and Spring Boot conventions

- Packages: `com.example.assessment.shortener.<feature>`. Constructor injection,
  immutable data where practical.
- Spotless (Google Java Format), SpotBugs, JUnit 5, JaCoCo. Spring Boot Test only where
  the Spring context is under test; temporary directories for persistence; inject
  `java.time.Clock` for time.
- Always use `./gradlew`, never a system Gradle. Preserve existing dependency versions
  unless a verified compatibility or security issue requires a change; OWASP
  Dependency-Check remains deferred unless explicitly required.

## 4. Lifecycle skills and independent review

- Canonical skills and shared rules live at `.agents/skills/<name>/SKILL.md` and
  `.agents/skills/CONTRACT.md`. The eight skills are `requirements`, `architecture`,
  `planning`, `implementation`, `testing`, `review`, `documentation`, `release`.
- `.claude/skills/<name>` are relative symlinks to canonical directories. Never duplicate
  skill content or add skills outside the canonical eight. Read applicable skills first.
  `make install-skills` creates missing symlinks without overwriting conflicts;
  `make verify-skills` validates the canonical skills and symlinks read-only.
- These skills serve the embedded orchestrator. Standalone Detent loads its own skills;
  do not sync the two sets.
- EGM or another external reviewer is optional, read-only independent review; not a
  runtime dependency. Do not install, port, or embed EGM internals or couple project
  approvals to EGM. Each provider task runs in a fresh context; same-context review is
  self-review and never labeled independent. Report provenance honestly.

## 5. Build and verification

- Use the root Makefile (`make help`); `MODULE` defaults to `orchestrator`.
- Fresh-clone setup: `make setup` runs `make install-hooks`, `make install-skills`, and
  `make verify-skills` in order and stops on the first failure; `make verify` includes
  `verify-skills`.
- Development: `make test-module MODULE=...` or targeted `go test`/Gradle tests.
  Final delivery: `make verify` (all gates, both applications). Report what was actually
  run and observed; if it could not run, say why.
- Never disable tests, weaken or suppress SpotBugs/Spotless findings, skip race
  detection, silently raise retry budgets, or bypass a failing gate. Fix root causes or
  report blockers.
- Deterministic tests must not require network access, provider credentials, or local
  machine state. Real-provider smoke tests are opt-in and read-only
  (`RUN_PROVIDER_SMOKE=1`) and cover both primary and fallback profiles.
- Every behavior change needs automated tests in its module once implementation is
  approved.

## 6. Autonomous execution policy

- Prefer the simplest solution, the standard library, and existing patterns. Avoid new
  dependencies and speculative abstractions.
- Make routine engineering decisions without asking; stop only for genuine blockers,
  destructive operations, security-sensitive actions, scope changes, or workspace
  conflicts that cannot be resolved safely.
- Implementation is authorized per the approved plan; routine engineering decisions
  are made without asking. Human approval and clarification checkpoints are owned by
  the operator: never fabricate or self-approve a decision. A supervising agent may
  submit an explicit operator approval or rejection noninteractively only when the
  operator issued that decision, using the pending checkpoint's token; orchestrated
  worker agents have no approval channel, and clarifications remain operator-only.

## 7. Security and human approval boundaries

- Never commit or log secrets. Provider credentials stay in provider configuration.
  Provider subprocesses receive an allowlisted environment; outputs are redacted.
- Keep provider environments isolated: native Claude uses the existing subscription login
  (no API key); Ollama fallback uses isolated temporary configuration and never modifies
  global `~/.ollama` or Claude settings.
- Fallback applies only to eligible provider failures after the primary attempt budget is
  exhausted; never use it to bypass approvals, security policy, verification failures, or
  retry budgets. Restore a mutating task checkpoint before retry or fallback.
- High-impact actions (destructive changes, scope expansion, security-sensitive or
  high-impact architecture changes, release/deployment) need a human approval checkpoint
  bound to workflow id, plan revision, checkpoint kind, and subject hash. Agents cannot
  approve their own restricted actions; orchestrated worker agents cannot submit operator
  decisions; stale or duplicate approvals are rejected.
- A workspace copy, worktree, or lock is not an OS security boundary; retain provider
  tool/sandbox restrictions, workspace integrity checks, and policy gates.
- Do not add authentication, network exposure, external services, Docker, Kubernetes,
  queues, vector databases, dashboards, enterprise RBAC/SSO, or persistence beyond the
  approved design without explicit authorization.
- State audit guarantees accurately: local JSON/JSONL state and artifact hashes provide
  local audit/traceability, not WORM storage, RBAC, or distributed immutability.

## 8. Workspace, documentation, and evidence

- Preserve user-owned changes and other agents' work. Never revert, overwrite, or restage
  changes you did not make; check `git status` and the target before editing. Touch only
  files your task needs. Stay inside this repository and its registered worktrees; do not
  modify global Git or agent configuration.
- Keep the tree free of build outputs, IDE files, runtime state, and temporary artifacts.
  Implemented orchestration workspaces must isolate agent edits from the main tree.
- Update existing documents; do not create task-specific evidence documents, redundant
  PRDs, plans, architecture, or traceability documents. While planning, only
  `docs/PRD.md`, `docs/PLAN.md`, and `docs/DECISIONS.md` exist under `docs/`.
- Collect formal assessment evidence only after final verification, from actual scenario
  results; the single final report is `docs/ASSESSMENT.md` (not generated during
  planning). Never invent command output, test results, versions, model identity, or
  evidence. Label mock and controlled-fault execution as such.

## 9. Git

- Follow [docs/GIT-WORKFLOW.md](docs/GIT-WORKFLOW.md). `main` is the protected, stable
  integration branch: do not implement changes or create commits directly on `main`, do
  not push directly to `main`, and enter `main` only through a pull request. Never bypass
  repository rulesets, Git hooks, required checks, or review requirements; never
  force-push or rewrite shared history. Stop at merge readiness unless explicitly
  authorized to merge.
- Create a dedicated branch for each issue or approved work package from the latest
  verified `origin/main` unless an approved dependency requires another branch, using
  `feat|fix|refactor|docs|test|chore/<issue-number>-<description>`. Keep unrelated
  changes out of the branch and pull request; pull requests include the related issue,
  change summary, acceptance criteria covered, verification results, known limitations,
  and security or architectural impact where applicable.
- Workspace isolation: each mutating agent or workflow owns its branch and dedicated Git
  worktree or isolated workspace; do not share a mutable checkout between independently
  executing agents, switch branches in another agent's worktree, or stash, reset, clean,
  or delete another agent's work without authorization. Read-only reviews may use an
  immutable commit or existing verified baseline. Automated dispatch must never implement
  directly in the primary checkout or bypass protected-branch policy, and worktree
  cleanup follows [docs/GIT-WORKFLOW.md](docs/GIT-WORKFLOW.md). The runtime
  orchestrator's documented isolated workspace copy under `var/workspaces/<id>` with its
  external Git directory is the current D6 implementation boundary, not an OS security
  boundary; see [docs/PRD.md](docs/PRD.md) §4 and [docs/DECISIONS.md](docs/DECISIONS.md) D6.
- Conventional Commits: `type: short imperative summary`. Historical assessment commits
  (`planning`, `implementation`) and workspace checkpoints under `var/` remain as
  documented in [docs/GRADER-NOTE.md](docs/GRADER-NOTE.md); runtime checkpoints are never
  committed.
- Hooks: `make install-hooks` (also part of `make setup`) sets repository-local
  `core.hooksPath=.githooks` without modifying global Git configuration. Both hooks
  run from the repository root.
  `pre-commit` checks only the staged index for whitespace errors and conflict markers
  without modifying or restaging files; `pre-push` runs `make verify`.
