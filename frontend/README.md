# DocuMind frontend

The web UI for [DocuMind](../README.md): upload PDFs, see what is stored, and ask questions answered from them. Built with React, TypeScript and Vite.

## Run it

Start the backend first (see the root README), then:

```powershell
npm install
npm run dev
```

Open `http://localhost:5173`. Vite proxies every `/api` request to `http://localhost:8080` (set in `vite.config.ts`), so no CORS setup is needed.

## Commands

| Command | What it does |
| --- | --- |
| `npm run dev` | Dev server with hot reload |
| `npm test` | Vitest, once. The API is mocked, so no backend is needed |
| `npm run test:watch` | Vitest in watch mode |
| `npm run lint` | ESLint |
| `npm run build` | Type-check, then build into `dist/` |

## Layout

```
src/
  api/          fetch client (timeouts, cancel, friendly errors) and response types
  components/   UploadPanel (upload + "Your documents"), ChatPanel, MessageList, SourceCard
  hooks/        useDocuments (list on load and refresh), useElapsedSeconds
  App.tsx       owns the documents list and shares it with both panels
```

Styles are plain CSS next to each component, with colours in `src/index.css` (light and dark).
