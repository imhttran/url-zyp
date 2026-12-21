# Sanitized generated task plans and dependency graphs

This is a minimal sanitized export of the generated planning artifacts and
task specifications from the three applied assessment workflows. It was
extracted from the source assessment repository’s gitignored
`var/workflows/` records after the workflows completed. Raw runtime state,
provider prompts/transcripts, approval tokens, and credentials are not
included. The final report is [../ASSESSMENT.md](../ASSESSMENT.md); key
sanitized execution events are in [execution-records.json](execution-records.json).

### A — Greenfield (`20261221-042225-638d16a7`)

Plan revision: 1; status: completed; provider: `claude`; origin: `REAL_PROVIDER`.

Task specifications from the final state (`state.json`):

| Key | Skill | Rev | Mutating | High impact | Attempts used/budget | Depends on | Write scope | Status |
| --- | --- | --: | --- | --- | --- | --- | --- | --- |
| `requirements` | requirements | 1 | no | no | 1/2 | — | — | done |
| `architecture` | architecture | 1 | no | no | 1/2 | requirements | — | done |
| `planning` | planning | 1 | no | no | 1/2 | architecture | — | done |
| `implementation` | implementation | 1 | yes | yes | 1/2 | architecture | `shortener/src/main/`, `shortener/src/test/java/com/example/assessment/shortener/ShortenerApplicationTests.java` | done |
| `testing` | testing | 1 | yes | no | 1/2 | implementation | `shortener/src/` | done |
| `documentation` | documentation | 1 | yes | no | 1/2 | testing | `shortener/openapi.yaml`, `shortener/README.md` | done |
| `review-correctness` | review | 1 | no | no | 1/2 | documentation | — | done |
| `review-security` | review | 1 | no | no | 1/2 | documentation | — | done |
| `release` | release | 1 | no | yes | 2/2 | implementation, testing, documentation, review-correctness, review-security | — | done |

Generated planning artifact `artifacts/r1/planning/a1/task-plan.md`:

```markdown
# Scenario A task plan

```
implementation -> testing -> documentation -> review-correctness --\
                                          \-> review-security -----> release
```

| Key | Mutating | Write scope | Attempts | High impact |
|---|---|---|---|---|
| implementation | yes | shortener/src/main/, ShortenerApplicationTests.java | 2 | yes |
| testing | yes | shortener/src/ | 2 | no |
| documentation | yes | shortener/openapi.yaml, shortener/README.md | 2 | no |
| review-correctness | no | none | 2 | no |
| review-security | no | none | 2 | no |
| release | no | none | 2 | yes |

## Notes
- Requirements artifact (ACs, NFRs) and design artifact (components, interfaces, tests) are the specification for every task.
- Implementation is high-impact because it adds the request-validation, redirect and persistence surface. Release is high-impact per AGENTS.md section 7.
- Testing may change shortener/src/main/ only to fix a defect shown by a failing test.
- The orchestrator chooses verification commands. The shortener gate is `make verify-module MODULE=shortener`.
- Documentation goes in shortener/README.md, so the root README.md is not in any write scope.
```


### B — Brownfield (`20261221-051336-75c09348`)

Plan revision: 2; status: completed; provider: `claude`; origin: `REAL_PROVIDER`.

Task specifications from the final state (`state.json`):

| Key | Skill | Rev | Mutating | High impact | Attempts used/budget | Depends on | Write scope | Status |
| --- | --- | --: | --- | --- | --- | --- | --- | --- |
| `requirements` | requirements | 1 | no | no | 1/2 | — | — | done |
| `impact` | architecture | 1 | no | no | 1/2 | — | — | done |
| `architecture` | architecture | 1 | no | no | 1/2 | requirements, impact | — | done |
| `planning` | planning | 1 | no | no | 2/2 | architecture | — | done |
| `implement-shortener` | implementation | 2 | yes | yes | 1/2 | architecture | `shortener/src/main/java/com/example/assessment/shortener/link/LinkController.java`, `shortener/src/main/java/com/example/assessment/shortener/link/LinkStore.java` | done |
| `test-shortener` | testing | 2 | yes | no | 1/2 | implement-shortener | `shortener/src/test/java/com/example/assessment/shortener/link/LinkApiTest.java`, `shortener/src/test/java/com/example/assessment/shortener/link/LinkStoreTest.java` | done |
| `document-shortener` | documentation | 2 | yes | no | 1/2 | test-shortener | `shortener/openapi.yaml`, `shortener/README.md` | done |
| `review-correctness` | review | 2 | no | no | 1/2 | document-shortener | — | done |
| `review-security` | review | 2 | no | no | 1/2 | document-shortener | — | done |
| `release-shortener` | release | 2 | no | no | 1/2 | implement-shortener, test-shortener, document-shortener, review-correctness, review-security | — | done |

Generated planning artifact `artifacts/r1/planning/a1/task-plan.md`:

```markdown
# Scenario B task plan

```
implement-shortener -> test-shortener -> document-shortener -> review-correctness -+-> release-readiness
                                                           \-> review-security ----+
```

| Key | Skill | Mutating | Write scope | Covers |
|---|---|---|---|---|
| implement-shortener | implementation | yes | LinkController.java, LinkStore.java | R1, R2 |
| test-shortener | testing | yes | LinkApiTest.java, LinkStoreTest.java | AC1.x, AC2.x, N1-N5 |
| document-shortener | documentation | yes | shortener/openapi.yaml, shortener/README.md | D1, D2 |
| review-correctness | review | no | none | requirements, compatibility, concurrency, docs accuracy |
| review-security | review | no | none | header construction, input validation, abuse risks |
| release-readiness | release | no | none | final gate over all results |

Notes:
- Root README.md is left out of scope: the request allows usage documentation in shortener/README.md.
- Testing writes test files only. A production defect it finds is reported as a failure, not fixed there, and no test is weakened to pass.
- Module gate: `make verify-module MODULE=shortener`. Delivery gate: `make verify`.
- No commits, pushes or evidence documents are planned.
```

Generated planning artifact `artifacts/r2/planning/a1/task-plan.md`:

```markdown
# Scenario B task plan, revision 2

## Why the replan
The review rejection says `controlled fault injection requested review changes`. It names no file or behavior, so there is no specific fix to plan.

## Starting state
The checkpoint log shows implement, test and document checkpoints, and the changes are in the workspace. Each mutating task checks what is there and edits only for a concrete gap. Making no change is a valid result.

## Graph
`implement-shortener` -> `test-shortener` -> `document-shortener` -> (`review-correctness`, `review-security`) -> `release-readiness`

## Ownership
| Task | Write scope |
|---|---|
| implement-shortener | LinkController.java, LinkStore.java |
| test-shortener | LinkApiTest.java, LinkStoreTest.java |
| document-shortener | shortener/openapi.yaml, shortener/README.md |
| reviews, release | none (read-only) |

## Verification
The orchestrator chooses and runs the verification commands. The design names `make verify-module MODULE=shortener`, and `make verify` for final delivery.
```

Generated planning artifact `artifacts/r2/planning/a2/replan-notes.md`:

```markdown
# Replan notes (revision 2)

## Trigger
`review_changes_required`: "controlled fault: review requested changes / BLOCKING: controlled fault injection requested review changes". This is injected, and it names no file, behavior or requirement.

## Existing work to reuse
- Checkpoints: implement-shortener (65c2a0d), test-shortener (f55b407), document-shortener (65c2a0d..62633f0).
- Read in this task: LinkController.java and LinkStore.java match the design (UTF-8 byte Location, unencodable URL rejected, alias pattern, reserved `error`, synchronized alias create, 409).
- Searched only by name: the alias and defect tests in LinkApiTest and LinkStoreTest, and the alias text in openapi.yaml and shortener/README.md. Their content was not reviewed in full.
- Nothing was built or run here, so no verification result is claimed.

## Rule for this revision
Mutating tasks check the existing files against the acceptance criteria and change them only for a concrete, reproducible gap. Leaving files unchanged is a valid result. Reviews stay independent and read-only and report what they actually find.

## Approval
implement-shortener keeps high_impact=true. The task graph needs human approval.
```


### C — Ambiguous requirements (`20261221-064026-10d2f722`)

Plan revision: 1; status: completed; provider: `claude`; origin: `REAL_PROVIDER`.

Task specifications from the final state (`state.json`):

| Key | Skill | Rev | Mutating | High impact | Attempts used/budget | Depends on | Write scope | Status |
| --- | --- | --: | --- | --- | --- | --- | --- | --- |
| `requirements` | requirements | 1 | no | no | 3/2 | — | — | done |
| `impact` | architecture | 1 | no | no | 3/2 | — | — | done |
| `architecture` | architecture | 1 | no | no | 3/2 | requirements, impact | — | done |
| `planning` | planning | 1 | no | no | 1/2 | architecture | — | done |
| `implement-expiration` | implementation | 1 | yes | yes | 1/2 | architecture | `shortener/src/main/java/com/example/assessment/shortener/link/`, `shortener/src/test/java/com/example/assessment/shortener/` | done |
| `test-expiration` | testing | 1 | yes | no | 1/2 | implement-expiration | `shortener/src/test/java/com/example/assessment/shortener/` | done |
| `document-expiration` | documentation | 1 | yes | no | 1/2 | test-expiration | `shortener/openapi.yaml`, `shortener/README.md`, `README.md` | done |
| `review-correctness` | review | 1 | no | no | 1/2 | document-expiration | — | done |
| `review-data-safety` | review | 1 | no | no | 1/2 | document-expiration | — | done |
| `release-readiness` | release | 1 | no | no | 1/2 | implement-expiration, test-expiration, document-expiration, review-correctness, review-data-safety | — | done |

Generated planning artifact `artifacts/r1/planning/a1/task-plan.md`:

```markdown
# Task plan: configurable link expiration (Scenario C)

## Graph

    implement-expiration -> test-expiration -> document-expiration -> {review-correctness, review-data-safety} -> release-readiness

## Coverage

| Requirement | Implement | Test | Document | Review |
| --- | --- | --- | --- | --- |
| FR-1 TTL configuration | implement-expiration | test-expiration | document-expiration | review-correctness |
| FR-2 expiry persisted at creation | implement-expiration | test-expiration | document-expiration | review-correctness |
| FR-3 stats | implement-expiration | test-expiration | document-expiration | review-correctness |
| FR-4, FR-5 redirect behavior | implement-expiration | test-expiration | document-expiration | review-correctness |
| FR-6, FR-7 legacy data and restart | implement-expiration | test-expiration | document-expiration | review-data-safety |
| FR-8 retention and reservation | implement-expiration | test-expiration | document-expiration | review-data-safety |
| FR-9 API and usage docs | - | - | document-expiration | both reviews |

## Notes

- Implementation updates existing constructors, fixtures and assertions so it passes its own verification gate. The testing task only adds coverage.
- The design leaves application.properties unchanged, so it is in no write scope. The 30d default lives in the property placeholder.
- Verification commands are chosen by the orchestrator.
```
