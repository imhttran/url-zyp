# AGENTS.md

Single authoritative instruction source for all coding agents. `CLAUDE.md` contains only
`@AGENTS.md`. Requirements/architecture: [docs/PRD.md](docs/PRD.md). Tasks, traceability,
and verification: [docs/PLAN.md](docs/PLAN.md). Decisions: [docs/DECISIONS.md](docs/DECISIONS.md).
Git workflow: [docs/GIT-WORKFLOW.md](docs/GIT-WORKFLOW.md).
Setup/commands: [README.md](README.md). Do not duplicate their contents here.

If this repository is checked out inside a parent workspace that has its own `AGENTS.md`,
follow that file too; this file takes precedence for repository-specific rules.

## 1. Project overview and current phase

- `shortener/`: Java 21 / Spring Boot module (`:shortener`, port 8082), the only
  application. Root Gradle configuration is shared Java configuration only.
- The assessment is complete. Its embedded orchestrator was retired
  ([D14](docs/DECISIONS.md#d14-retire-the-embedded-orchestrator)) and is preserved at tag
  `submission-v1`. Do not restore it or copy Detent code into this repository.
- New work starts from a GitHub issue and follows
  [docs/GIT-WORKFLOW.md](docs/GIT-WORKFLOW.md).
- Governed workflows run with standalone [Detent](https://github.com/imhttran/Detent),
  configured by [detent.json](detent.json) (see
  [README.md](README.md#running-workflows-with-detent)). Detent owns lifecycle skills,
  scheduling, approvals, retry budgets, providers, and workflow state; do not duplicate
  them here.
- Runtime state, workspaces, and artifacts live under `var/` (gitignored) and are never
  committed.

## 2. Java 21 and Spring Boot conventions

- Packages: `com.example.assessment.shortener.<feature>`. Constructor injection,
  immutable data where practical.
- Spotless (Google Java Format), SpotBugs, JUnit 5, JaCoCo. Spring Boot Test only where
  the Spring context is under test; temporary directories for persistence; inject
  `java.time.Clock` for time.
- Always use `./gradlew`, never a system Gradle. Preserve existing dependency versions
  unless a verified compatibility or security issue requires a change; OWASP
  Dependency-Check remains deferred unless explicitly required.
- Format with `make format`; do not hand-format. Comments explain non-obvious intent only.
- Validate input at trust boundaries and fail with actionable errors. No unused code,
  commented-out code, or placeholders.

## 3. Build and verification

- Use the root Makefile (`make help`). Fresh-clone setup: `make setup`.
- Development: `make test` or targeted Gradle tests. Final delivery: `make verify` (all
  gates: tests, Spotless, SpotBugs, JaCoCo). Report what was actually run and observed;
  if it could not run, say why.
- Never disable tests, weaken or suppress SpotBugs/Spotless findings, silently raise
  retry budgets, or bypass a failing gate. Fix root causes or report blockers.
- Deterministic tests must not require network access, provider credentials, or local
  machine state.
- Every behavior change needs automated tests.
- Keep `detent.json` consistent with the Makefile targets it calls; change them in the
  same commit.
- Independent review is read-only and runs in a fresh context; same-context review is
  self-review and never labeled independent. EGM or another external reviewer is
  optional and never an approval authority; do not install, port, or embed EGM internals.
  Report provenance honestly.

## 4. Autonomous execution policy

- Prefer the simplest solution, the standard library, and existing patterns. Avoid new
  dependencies and speculative abstractions.
- Make routine engineering decisions without asking; stop only for genuine blockers,
  destructive operations, security-sensitive actions, scope changes, or workspace
  conflicts that cannot be resolved safely.
- Human approval and clarification checkpoints are owned by the operator: never fabricate
  or self-approve a decision. A supervising agent may submit an explicit operator approval
  or rejection noninteractively only when the operator issued that decision, using the
  pending checkpoint's token; workflow worker agents have no approval channel, and
  clarifications remain operator-only.

## 5. Security and human approval boundaries

- Never commit or log secrets. Provider credentials stay in provider configuration;
  never modify global Claude, Ollama, or Detent configuration.
- Never use provider retry or fallback to bypass approvals, security policy,
  verification failures, or retry budgets.
- High-impact actions (destructive changes, scope expansion, security-sensitive or
  high-impact architecture changes, release/deployment) need a human approval checkpoint
  bound to workflow id, plan revision, checkpoint kind, and subject hash. Agents cannot
  approve their own restricted actions; workflow worker agents cannot submit operator
  decisions; stale or duplicate approvals are rejected.
- A workspace copy, worktree, or lock is not an OS security boundary; retain provider
  tool/sandbox restrictions, workspace integrity checks, and policy gates.
- Do not add authentication, network exposure, external services, Docker, Kubernetes,
  queues, vector databases, dashboards, enterprise RBAC/SSO, or persistence beyond the
  approved design without explicit authorization.
- State audit guarantees accurately: local JSON/JSONL state and artifact hashes provide
  local audit/traceability, not WORM storage, RBAC, or distributed immutability.

## 6. Workspace, documentation, and evidence

- Preserve user-owned changes and other agents' work. Never revert, overwrite, or restage
  changes you did not make; check `git status` and the target before editing. Touch only
  files your task needs. Stay inside this repository and its registered worktrees; do not
  modify global Git or agent configuration.
- Keep the tree free of build outputs, IDE files, runtime state, and temporary artifacts.
- Update existing documents; do not create task-specific evidence documents, redundant
  PRDs, plans, architecture, or traceability documents.
- `docs/ASSESSMENT.md`, `docs/GRADER-NOTE.md`, `docs/evidence/`, and `scenarios/` are
  frozen assessment evidence: do not edit them. The paths and commands in them refer to
  `submission-v1`.
- Never invent command output, test results, versions, model identity, or evidence. Label
  mock and controlled-fault execution as such.

## 7. Git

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
  cleanup follows [docs/GIT-WORKFLOW.md](docs/GIT-WORKFLOW.md).
- Conventional Commits: `type: short imperative summary`. Historical assessment commits
  (`planning`, `implementation`) and workspace checkpoints under `var/` remain as
  documented in [docs/GRADER-NOTE.md](docs/GRADER-NOTE.md); runtime checkpoints are never
  committed.
- Hooks: `make install-hooks` (run by `make setup`) sets repository-local
  `core.hooksPath=.githooks` without modifying global Git configuration. Both hooks
  run from the repository root.
  `pre-commit` checks only the staged index for whitespace errors and conflict markers
  without modifying or restaging files; `pre-push` runs `make verify`.
