# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

DocuMind is a portfolio RAG (retrieval-augmented generation) app: users ingest documents and ask questions answered from their content.

**Current state:** the RAG pipeline and its React UI both work locally (see README.md).

- `POST /api/documents` ingests a PDF: validate, split into chunks, embed with `nomic-embed-text`, store in pgvector, replacing any earlier upload of the same file name in one transaction (package `document`).
- `GET /api/documents` lists the distinct stored file names with chunk counts, read from the `vector_store` table's `metadata` JSON (`DocumentCatalog`, package `document`). The vector store API can only search, hence the direct SQL.
- `POST /api/chat` answers from the retrieved chunks with `llama3.2:1b` and returns sources. It returns "I don't know" without calling the LLM when nothing passes the similarity threshold (package `chat`).
- Package `embedding` wraps the Ollama embedding model to add nomic's task prefixes. Package `config` holds the `documind.rag.*` settings.
- Errors are returned as `ProblemDetail`. Chat model calls are limited to two attempts.
- Tests run without Postgres or Ollama (mocks, plus H2 for the transaction rollback test).
- The React UI in `frontend/` (React 19, TypeScript, Vite, Vitest) is a separate app: drag-and-drop PDF upload, a "Your documents" list that loads on start and refreshes after uploads, chat with "Retrieved passages", cancel and timeouts. When no documents are stored the chat says "Upload a PDF first" and asking is disabled. `App` owns the documents list (`useDocuments`) and passes it to both panels. Its tests mock `src/api/client`.

Everything under "Planned" below is not built yet, so don't assume it exists.

## Stack

- Java 25, Spring Boot 4.1 (parent POM 4.1.2), Maven via the wrapper.
- Starters: `spring-boot-starter-webmvc` (servlet-based Spring MVC, not WebFlux) and `spring-boot-starter-actuator`. In Spring Boot 4 each starter has a matching test starter (`spring-boot-starter-webmvc-test`, `spring-boot-starter-actuator-test`). When adding a starter, add its `-test` counterpart too.
- Spring AI 2.0.3 with Ollama (chat and embeddings, local models) and the pgvector store. PostgreSQL runs in Docker (`compose.yaml`).
- Frontend (`frontend/`): Node 20.19+ or 22.12+, npm, React + TypeScript + Vite. The dev server proxies `/api` to `localhost:8080`, so the backend has no CORS config. Don't add one.
- Base package: `com.sahithi.documind`. New components must live under it for component scanning. The Maven groupId is `com.sahithi`, matching the base package.
- Config is YAML only: `src/main/resources/application.yaml`. Don't add `.properties` files.
- The empty `<licenses>`, `<developers>`, and `<scm>` elements in `pom.xml` are deliberate overrides that stop those values being inherited from the parent POM (see HELP.md). Don't remove them.

### Planned

- **Generation:** swap the local chat model for the Claude API (embeddings stay local).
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

Frontend commands run in `frontend/`:

```
npm install
npm run dev        # http://localhost:5173, proxies /api to :8080
npm test           # Vitest, no backend needed
npm run lint
npm run build      # tsc -b, then vite build
```

Java has no linter or formatter and uses tab indentation. The frontend uses ESLint (`npm run lint`), 2-space indentation and no semicolons.

## Working conventions

- Keep changes small and focused. Avoid sweeping refactors unless asked.
- Write tests for new code.
- A backend API change that the UI uses must update `frontend/src/api/types.ts` and `client.ts` in the same change.
- After making changes, briefly explain what changed and why.
- Never commit secrets (API keys, DB passwords, AWS credentials). Pull them from environment variables or untracked local config.
