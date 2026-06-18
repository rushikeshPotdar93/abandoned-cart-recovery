# Abandoned Cart Recovery — developer task runner.
# Thin wrapper over Maven so common workflows have short, memorable commands.
# Override the Maven binary if needed, e.g. `make test MVN=./mvnw`.

MVN ?= mvn

.DEFAULT_GOAL := help

.PHONY: help clean compile test verify package install tree ci

help: ## Show this help
	@grep -E '^[a-zA-Z_-]+:.*?## .*$$' $(MAKEFILE_LIST) \
		| awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-10s\033[0m %s\n", $$1, $$2}'

clean: ## Remove build output (target/)
	$(MVN) clean

compile: ## Compile main sources
	$(MVN) compile

test: ## Run the unit test suite
	$(MVN) test

verify: ## Run tests + any verification bound to the verify phase
	$(MVN) verify

package: ## Build the jar (skips re-running tests if already verified)
	$(MVN) package

install: ## Install the artifact into the local Maven repository
	$(MVN) install

tree: ## Print the dependency tree
	$(MVN) dependency:tree

ci: ## Clean build + tests (use in CI)
	$(MVN) -B clean test
