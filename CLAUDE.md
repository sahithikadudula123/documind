# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

DocuMind is a portfolio RAG (retrieval-augmented generation) app: users ingest documents and ask questions answered from their content.

**Current state:** a freshly generated Spring Boot skeleton. The only code is the entry point `DocumindApplication` and a `contextLoads` smoke test. Everything under "Planned" below is not built yet, so don't assume it exists.

## Stack

- Java 25, Spring Boot 4.1 (parent POM 4.1.2), Maven via the wrapper.
- Starters: `spring-boot-starter-webmvc` (servlet-based Spring MVC, not WebFlux) and `spring-boot-starter-actuator`. In Spring Boot 4 each starter has a matching test starter (`spring-boot-starter-webmvc-test`, `spring-boot-starter-actuator-test`). When adding a starter, add its `-test` counterpart too.
- Base package: `com.sahithi.documind`. New components must live under it for component scanning. The Maven groupId is `com.sahithi`, matching the base package.
- Config is YAML only: `src/main/resources/application.yaml`. Don't add `.properties` files.
- The empty `<licenses>`, `<developers>`, and `<scm>` elements in `pom.xml` are deliberate overrides that stop those values being inherited from the parent POM (see HELP.md). Don't remove them.

### Planned

- **AI:** Spring AI 2.0 with Ollama for both chat and embeddings, running models locally.
- **Vector store:** PostgreSQL with pgvector, run in Docker for local development.
- **Frontend:** React + Vite, as a separate app.
- **Deploy:** AWS, later.

## Commands

Development is on Windows: use `.\mvnw.cmd` in PowerShell (or `./mvnw` in Git Bash).

```
.\mvnw.cmd spring-boot:run                                       # run the app (port 8080)
.\mvnw.cmd test                                                  # all tests
.\mvnw.cmd test -Dtest=DocumindApplicationTests                  # single test class
.\mvnw.cmd test -Dtest=DocumindApplicationTests#contextLoads     # single test method
.\mvnw.cmd clean package                                         # build jar into target/
```

No linter or formatter is configured. Existing sources use tab indentation.

## Working conventions

- Keep changes small and focused. Avoid sweeping refactors unless asked.
- Write tests for new code.
- After making changes, briefly explain what changed and why.
- Never commit secrets (API keys, DB passwords, AWS credentials). Pull them from environment variables or untracked local config.
