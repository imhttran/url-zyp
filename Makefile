.DEFAULT_GOAL := help
SHELL := /bin/sh

GRADLEW := ./gradlew $(GRADLE_FLAGS)
GRADLE_FLAGS ?=
GO ?= go
MODULE ?= orchestrator
# Check-only (never rewrites files); run from orchestrator/.
GO_LINT = test -z "$$(gofmt -l $$(find . -name '*.go' -type f -not -path './build/*'))" && $(GO) vet ./...

.PHONY: help build run test test-module verify-module format lint coverage verify clean install-hooks install-skills verify-skills test-scripts setup smoke

help: ## Display available targets
	@grep -hE '^[a-zA-Z0-9_-]+:.*?## .*$$' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-16s\033[0m %s\n", $$1, $$2}'

build: ## Build all applications (Go orchestrator, Java shortener)
	cd orchestrator && mkdir -p bin && $(GO) build -o bin/orchestrator ./cmd/orchestrator
	$(GRADLEW) :shortener:build

run: ## Run an application (MODULE=orchestrator|shortener)
	@case "$(MODULE)" in orchestrator|shortener) : ;; *) echo "Unknown module '$(MODULE)'. Use orchestrator or shortener." >&2; exit 2 ;; esac
	@case "$(MODULE)" in orchestrator) cd orchestrator && $(GO) run ./cmd/orchestrator ;; shortener) $(GRADLEW) :shortener:bootRun ;; esac

test: ## Run automated tests for all applications
	cd orchestrator && $(GO) test ./...
	$(GRADLEW) :shortener:test

test-module: ## Run tests for one module (MODULE=orchestrator|shortener)
	@case "$(MODULE)" in orchestrator|shortener) : ;; *) echo "Unknown module '$(MODULE)'. Use orchestrator or shortener." >&2; exit 2 ;; esac
	@case "$(MODULE)" in orchestrator) cd orchestrator && $(GO) test ./... ;; shortener) $(GRADLEW) :shortener:test ;; esac

verify-module: ## Verify one module with all quality gates (MODULE=orchestrator|shortener)
	@case "$(MODULE)" in orchestrator|shortener) : ;; *) echo "Unknown module '$(MODULE)'. Use orchestrator or shortener." >&2; exit 2 ;; esac
	@case "$(MODULE)" in \
		orchestrator) cd orchestrator && $(GO_LINT) && $(GO) test -race ./... && mkdir -p build && $(GO) test -coverprofile=build/coverage.out ./... && $(GO) tool cover -func=build/coverage.out && $(GO) build -o /dev/null ./... ;; \
		shortener) $(GRADLEW) :shortener:clean :shortener:build ;; \
	esac

format: ## Apply formatting to all applications
	cd orchestrator && $(GO) fmt ./...
	$(GRADLEW) :shortener:spotlessApply

lint: ## Check formatting and static analysis for all applications
	cd orchestrator && $(GO_LINT)
	$(GRADLEW) :shortener:spotlessCheck :shortener:spotbugsMain :shortener:spotbugsTest

coverage: ## Generate coverage reports for both applications
	cd orchestrator && mkdir -p build && $(GO) test -coverprofile=build/coverage.out ./... && $(GO) tool cover -func=build/coverage.out
	$(GRADLEW) :shortener:jacocoTestReport

verify: ## Execute complete build and quality checks for both applications
	$(MAKE) verify-skills
	$(MAKE) test-scripts
	$(MAKE) verify-module MODULE=orchestrator
	$(MAKE) verify-module MODULE=shortener

clean: ## Remove build artifacts (runtime data under var/ is preserved)
	cd orchestrator && rm -rf bin build coverage.out
	$(GRADLEW) :shortener:clean

install-hooks: ## Configure repository-local Git hooks
	git config --local core.hooksPath .githooks
	chmod +x .githooks/pre-commit .githooks/pre-push

install-skills: ## Install missing Claude skill symlinks
	sh scripts/install-skills.sh

verify-skills: ## Validate canonical skills and Claude symlinks
	sh scripts/install-skills.sh --check

test-scripts: ## Run tests for repository setup scripts
	sh scripts/install-skills.test.sh

setup: ## Configure repository-local hooks and Claude skills
	$(MAKE) install-hooks
	$(MAKE) install-skills
	$(MAKE) verify-skills

smoke: ## Run opt-in read-only real-provider smoke tests
	cd orchestrator && RUN_PROVIDER_SMOKE=1 $(GO) test ./internal/provider -run TestProviderSmokeReadOnly -v
