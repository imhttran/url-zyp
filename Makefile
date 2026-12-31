.DEFAULT_GOAL := help
SHELL := /bin/sh

GRADLEW := ./gradlew $(GRADLE_FLAGS)
GRADLE_FLAGS ?=

.PHONY: help build run test format lint coverage verify clean install-hooks setup

help: ## Display available targets
	@grep -hE '^[a-zA-Z0-9_-]+:.*?## .*$$' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-16s\033[0m %s\n", $$1, $$2}'

build: ## Build the shortener (compile, tests, and quality checks)
	$(GRADLEW) :shortener:build

run: ## Run the shortener on port 8082
	$(GRADLEW) :shortener:bootRun

test: ## Run automated tests
	$(GRADLEW) :shortener:test

format: ## Apply formatting
	$(GRADLEW) :shortener:spotlessApply

lint: ## Check formatting and static analysis
	$(GRADLEW) :shortener:spotlessCheck :shortener:spotbugsMain :shortener:spotbugsTest

coverage: ## Generate the coverage report
	$(GRADLEW) :shortener:jacocoTestReport

verify: ## Run all quality gates from a clean build (tests, Spotless, SpotBugs, JaCoCo)
	$(GRADLEW) :shortener:clean :shortener:build

clean: ## Remove build artifacts (runtime data under var/ is preserved)
	$(GRADLEW) :shortener:clean

install-hooks: ## Configure repository-local Git hooks
	git config --local core.hooksPath .githooks
	chmod +x .githooks/pre-commit .githooks/pre-push

setup: install-hooks ## Configure a fresh clone
