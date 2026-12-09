# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

DocuMind is a portfolio RAG (retrieval-augmented generation) app: users ingest documents and ask questions answered from their content.

**Current state:** the backend RAG pipeline works locally (see README.md).

- `POST /api/documents` ingests a PDF: validate, split into chunks, embed with `nomic-embed-text`, store in pgvector, replacing any earlier upload of the same file name in one transaction (package `document`).
- `POST /api/chat` answers from the retrieved chunks with `llama3.2:1b` and returns sources. It returns "I don't know" without calling the LLM when nothing passes the similarity threshold (package `chat`).
- Package `embedding` wraps the Ollama embedding model to add nomic's task prefixes. Package `config` holds the `documind.rag.*` settings.
- Errors are returned as `ProblemDetail`. Chat model calls are limited to two attempts.
- Tests run without Postgres or Ollama (mocks, plus H2 for the transaction rollback test).

Everything under "Planned" below is not built yet, so don't assume it exists.

## Stack

- Java 25, Spring Boot 4.1 (parent POM 4.1.2), Maven via the wrapper.
- Starters: `spring-boot-starter-webmvc` (servlet-based Spring MVC, not WebFlux) and `spring-boot-starter-actuator`. In Spring Boot 4 each starter has a matching test starter (`spring-boot-starter-webmvc-test`, `spring-boot-starter-actuator-test`). When adding a starter, add its `-test` counterpart too.
- Spring AI 2.0.3 with Ollama (chat and embeddings, local models) and the pgvector store. PostgreSQL runs in Docker (`compose.yaml`).
- Base package: `com.sahithi.documind`. New components must live under it for component scanning. The Maven groupId is `com.sahithi`, matching the base package.
- Config is YAML only: `src/main/resources/application.yaml`. Don't add `.properties` files.
- The empty `<licenses>`, `<developers>`, and `<scm>` elements in `pom.xml` are deliberate overrides that stop those values being inherited from the parent POM (see HELP.md). Don't remove them.

### Planned

- **Generation:** swap the local chat model for the Claude API (embeddings stay local).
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
