# DocuMind

Ask questions about your PDFs and get answers drawn from their content, with the file and page they came from.

![DocuMind: a document list, a question and an answer with its retrieved passages](docs/screenshot.png)

DocuMind is a retrieval-augmented generation (RAG) app: a React web UI on top of a Spring Boot and Spring AI backend. It runs entirely on your own machine: Ollama serves both models and PostgreSQL with pgvector stores the embeddings, so no document leaves the computer and no API key is needed.

- Upload a PDF and it is split into chunks, embedded and stored.
- Ask a question and the most similar chunks are retrieved and passed to the model.
- If nothing is similar enough, the answer is `I don't know` and the model is never called.

## Architecture

```mermaid
flowchart TD
    UI["React UI (Vite dev server, /api proxy)"]

    UI -- "POST /api/documents" --> PDF
    UI -- "GET /api/documents" --> List[List files and chunk counts]
    UI -- "POST /api/chat" --> Q

    subgraph Ingestion["Ingestion: POST /api/documents"]
        PDF[PDF upload] --> Chunks[Text chunks]
        Chunks --> DocEmbed[nomic-embed-text]
    end

    DocEmbed --> DB[(PostgreSQL + pgvector)]
    DB --> List

    subgraph Chat["Question answering: POST /api/chat"]
        Q[Question] --> QueryEmbed[nomic-embed-text]
        QueryEmbed --> Retrieve[Retrieve top 4 chunks]
        Retrieve --> Threshold{Similarity >= 0.58?}
        Threshold -- yes --> LLM[llama3.2:1b]
        LLM --> Answer[Answer + sources]
        Threshold -- no --> IDK["I don't know"]
    end

    DB --> Retrieve
```

## Features

The web UI:

- **Drag-and-drop upload** of a PDF, or pick one with the keyboard. Files are checked in the browser (PDF only, one at a time, up to 10 MB) before anything is sent.
- **Documents list** ("Your documents"): each stored file with its chunk count. It loads when the page opens and refreshes after every upload.
- **Cancel and timeouts**: uploads and questions show elapsed time and can be cancelled. A request that takes more than two minutes is given up, with a message saying the server may still finish.
- **"Retrieved passages"**: every answer lists the chunks it was built from, with file name, page and a snippet.
- **Clear empty and error states**: with no documents the chat says "Upload a PDF first" and asking is disabled. A stopped backend, a model that is down and a rejected file each get their own message.
- **Keyboard accessibility**: everything works without a mouse, Enter sends and Shift+Enter adds a line, focus returns to a sensible place after Cancel, the conversation can be scrolled from the keyboard, and progress and errors are announced to screen readers.
- **Narrow screens**: the two panels stack into one column on small screens.

The backend: `POST /api/documents`, `GET /api/documents` and `POST /api/chat`, described under [API examples](#api-examples).

## Tech stack

| Area | Choice |
| --- | --- |
| Language | Java 25 |
| Framework | Spring Boot 4.1 (Spring MVC, Actuator, Validation) |
| AI | Spring AI 2.0.3 |
| Models (via Ollama) | `llama3.2:1b` for answers, `nomic-embed-text` for embeddings (768 dimensions) |
| Vector store | PostgreSQL 17 with pgvector (HNSW index, cosine distance), in Docker |
| PDF parsing | Spring AI PDF document reader |
| Frontend | React 19, TypeScript, Vite; Vitest and Testing Library |
| Build and test | Maven wrapper, JUnit, Mockito, H2 (for the transaction rollback test) |

## Running it on Windows

### Prerequisites

- JDK 25
- [Docker Desktop](https://www.docker.com/products/docker-desktop/), running
- [Ollama](https://ollama.com/download/windows)

### Steps

All commands are PowerShell, run from the project folder.

1. Start PostgreSQL with pgvector:

   ```powershell
   docker compose up -d
   ```

2. Download the two models:

   ```powershell
   ollama pull llama3.2:1b
   ollama pull nomic-embed-text
   ```

3. Keep only one model in memory at a time, which helps on a machine with limited RAM:

   ```powershell
   setx OLLAMA_MAX_LOADED_MODELS 1
   ```

   `setx` only affects processes started afterwards, so quit Ollama from the system tray and start it again.

4. Build and run:

   ```powershell
   .\mvnw.cmd -DskipTests package
   java -Xmx512m -jar target\documind-0.0.1-SNAPSHOT.jar
   ```

The API is now on `http://localhost:8080`, with a health check at `/actuator/health`.

The database password defaults to the local development value in `compose.yaml`. Set the `DB_PASSWORD` environment variable if your database uses a different one.

To run the tests (neither Docker nor Ollama is needed):

```powershell
.\mvnw.cmd test
```

## Frontend

The UI lives in [`frontend/`](frontend/) and is built with React, TypeScript and Vite. It needs [Node.js](https://nodejs.org/) 20.19, 22.12 or newer, and the backend running as described above.

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`.

The browser only talks to the Vite dev server, which forwards every request starting with `/api` to the backend on `http://localhost:8080` (see [`frontend/vite.config.ts`](frontend/vite.config.ts)). That is why the backend needs no CORS configuration. If the backend runs elsewhere, change the proxy target there.

Other commands, all run from `frontend/`:

```powershell
npm test          # unit and component tests (no backend needed)
npm run lint
npm run build     # type-check, then build into frontend/dist
```

See [`frontend/README.md`](frontend/README.md) for the source layout.

## API examples

### Upload a PDF

Use `curl.exe`, because plain `curl` in Windows PowerShell is an alias for `Invoke-WebRequest`.

```powershell
curl.exe -F "file=@C:\path\to\document.pdf" http://localhost:8080/api/documents
```

Returns `201 Created` (values depend on your file):

```json
{ "fileName": "document.pdf", "pages": 3, "chunks": 7 }
```

Files are limited to 10 MB. Uploading a file with the same name again replaces its chunks.

### List stored documents

```powershell
Invoke-RestMethod http://localhost:8080/api/documents
```

Returns `200 OK` with each distinct file name and how many chunks are stored for it, sorted by name (an empty array when nothing is stored):

```json
[
  { "fileName": "document.pdf", "chunks": 7 }
]
```

### Ask a question

```powershell
$body = @{ question = "What is retrieval-augmented generation?" } | ConvertTo-Json

$response = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/chat `
    -ContentType "application/json" -Body $body

$response.answer
$response.sources | Format-List
```

Response shape:

```json
{
  "answer": "...",
  "sources": [
    { "fileName": "document.pdf", "page": 1, "snippet": "First 200 characters of the chunk..." }
  ]
}
```

When the documents don't cover the question:

```json
{ "answer": "I don't know", "sources": [] }
```

## Key design decisions

**PDFs are identified by their magic bytes.** The upload must start with `%PDF-`. A file name or content type is supplied by the client and proves nothing. Empty, corrupt, password-protected and text-free (scanned) PDFs are rejected with a clear `400`.

**Rules go in the system prompt, document text goes in the user message.** Uploaded documents are untrusted input and may contain text such as "ignore your instructions". Keeping the rules apart from the context, and telling the model to treat the context as data, reduces the risk of prompt injection. It does not eliminate it.

**"I don't know" without calling the LLM.** If no retrieved chunk reaches the similarity threshold, the service returns immediately. A model that is never asked cannot make something up, and the request is much cheaper. If the model itself replies "I don't know", no sources are cited.

**nomic task prefixes via an `EmbeddingModel` decorator.** `nomic-embed-text` was trained with `search_document:` and `search_query:` prefixes. [`NomicPrefixEmbeddingModel`](src/main/java/com/sahithi/documind/embedding/NomicPrefixEmbeddingModel.java) wraps the Ollama model and adds them, so the vector store and services need no changes and the stored text stays clean. It relies on how `PgVectorStore` in Spring AI 2.0.3 calls the model, so recheck it when upgrading.

**Re-uploading replaces a document in one transaction.** The old chunks are deleted and the new ones added together. If embedding or storage fails, the delete is rolled back and the previous version stays searchable.

**Errors are `ProblemDetail` responses (RFC 9457).** Invalid input returns `400`, and an unavailable model or database returns `503`, with a readable message instead of a stack trace.

**Retries are limited.** Spring AI's defaults allow up to 10 retries with a backoff that grows to 3 minutes. Here a failing chat call is tried twice, 500 ms apart, then returns `503`. Note that `spring.ai.retry.max-attempts` counts retries, so it is set to `1`. Embedding calls are not retried.

## Results

### Why retrieval matters

Asked what RAG means **without** retrieval, llama3.2 confidently answered that it stands for **"Referral Aggregation Group"**. It stands for retrieval-augmented generation. Grounding answers in retrieved text, and refusing when there is none, is the point of this project.

### Similarity scores

Cosine similarity between questions and retrieved chunks:

| Stage | Relevant questions | Off-topic questions | Threshold |
| --- | --- | --- | --- |
| Before text cleanup | 0.52 – 0.63 | not recorded | – |
| After cleanup + nomic prefixes | 0.64 – 0.72 | 0.47 – 0.52 | 0.58 |

Normalising whitespace in the extracted text and adding the task prefixes raised the relevant scores and left a clear gap below them, so the threshold sits in that gap. These numbers come from a very small test of three questions, so treat 0.58 as a starting point, not a tuned value. It is configurable as `documind.rag.similarity-threshold` in `application.yaml`.

If you change how text is cleaned or embedded, upload your documents again so the stored vectors match.

## Limitations

- **Answer quality** is limited by the 1B-parameter model, chosen to run on modest hardware.
- **Evaluation is thin:** only three test questions, so the threshold and chunk size are not validated.
- **No OCR**, so scanned PDFs are rejected.
- **No authentication.** Every user shares one document collection, and documents are keyed by file name. Run it locally only.
- **No request timeout** is configured for Ollama, so the retry limit does not help if Ollama hangs instead of failing. The UI gives up after two minutes, but the backend keeps working.

## Next steps

- Build a larger evaluation set and tune the threshold, chunk size and top-k against it.
- Move answer generation to the Claude API, keeping embeddings local. Retrieved text would then be sent to Anthropic, and an API key would be needed.
- Deploy to AWS.

## Built with Claude Code

I built DocuMind with [Claude Code](https://claude.com/claude-code), in small stages that each followed the same loop:

1. **Plan:** agree on the scope and approach before any code is written.
2. **Review:** read the plan, question it and adjust it.
3. **Staged build:** implement one slice at a time, with tests.
4. **Verify:** run the tests and try the behaviour against the real database and models.
5. **Commit:** only once the stage works.

[`CLAUDE.md`](CLAUDE.md) holds the project context and conventions that Claude Code follows.
