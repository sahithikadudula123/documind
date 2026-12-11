import type {
  ChatResponse,
  IngestResult,
  ProblemDetail,
  StoredDocument,
} from './types'

export const REQUEST_TIMEOUT_MS = 120_000
/** Listing documents is a quick database read, so it gives up sooner. */
export const LIST_TIMEOUT_MS = 15_000

export type ApiErrorKind = 'timeout' | 'cancelled' | 'network' | 'http'

/** The only error the client throws. `message` is safe to show to the user. */
export class ApiError extends Error {
  readonly kind: ApiErrorKind
  readonly status?: number

  constructor(kind: ApiErrorKind, message: string, status?: number) {
    super(message)
    this.name = 'ApiError'
    this.kind = kind
    this.status = status
  }
}

export interface RequestOptions {
  /** Abort this to cancel the request. */
  signal?: AbortSignal
  /** Overrides REQUEST_TIMEOUT_MS. */
  timeoutMs?: number
}

const UNREACHABLE =
  "Can't reach the DocuMind server. Is it running on port 8080?"

export function uploadDocument(
  file: File,
  options: RequestOptions = {},
): Promise<IngestResult> {
  const body = new FormData()
  body.append('file', file)
  // No Content-Type header: the browser adds it with the multipart boundary.
  return send('/api/documents', { method: 'POST', body }, options, (detail) =>
    detail ?? "That file couldn't be processed.",
  )
}

export function listDocuments(
  options: RequestOptions = {},
): Promise<StoredDocument[]> {
  return send(
    '/api/documents',
    { method: 'GET' },
    { timeoutMs: LIST_TIMEOUT_MS, ...options },
    () => "Couldn't load your documents.",
  )
}

export function askQuestion(
  question: string,
  options: RequestOptions = {},
): Promise<ChatResponse> {
  const init = {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ question }),
  }
  // The backend's 400 detail here is only "Invalid request content."
  return send('/api/chat', init, options, () => 'Please enter a question.')
}

async function send<T>(
  url: string,
  init: RequestInit,
  { signal, timeoutMs = REQUEST_TIMEOUT_MS }: RequestOptions,
  badRequestMessage: (detail?: string) => string,
): Promise<T> {
  const controller = new AbortController()
  let timedOut = false
  const timer = setTimeout(() => {
    timedOut = true
    controller.abort()
  }, timeoutMs)
  const cancel = () => controller.abort()
  signal?.addEventListener('abort', cancel)
  if (signal?.aborted) cancel()

  try {
    const response = await fetch(url, {
      ...init,
      signal: controller.signal,
    })
    // Read the body here so the timeout and Cancel cover it too.
    const text = await response.text()
    if (!response.ok) {
      throw httpError(response.status, text, badRequestMessage)
    }
    try {
      return JSON.parse(text) as T
    } catch {
      throw new ApiError(
        'http',
        'The server sent an unexpected response.',
        response.status,
      )
    }
  } catch (error) {
    if (error instanceof ApiError) throw error
    if (timedOut) {
      throw new ApiError('timeout', 'The request took too long')
    }
    if (controller.signal.aborted) {
      throw new ApiError('cancelled', 'Request cancelled.')
    }
    throw new ApiError('network', UNREACHABLE)
  } finally {
    clearTimeout(timer)
    signal?.removeEventListener('abort', cancel)
  }
}

function httpError(
  status: number,
  text: string,
  badRequestMessage: (detail?: string) => string,
): ApiError {
  const detail = problemDetail(text)
  let message: string
  if (status === 400) {
    message = badRequestMessage(detail)
  } else if (status === 413) {
    message = 'That file is too large. The limit is 10 MB.'
  } else if (status === 503 && detail) {
    message = `${detail} Check that Ollama and Postgres are running.`
  } else if (status === 502 || status === 504 || (status >= 500 && !text)) {
    // The Vite proxy answers 502 with an empty body when the backend is down.
    message = UNREACHABLE
  } else {
    message = `Something went wrong (status ${status}).`
  }
  return new ApiError('http', message, status)
}

function problemDetail(text: string): string | undefined {
  try {
    return (JSON.parse(text) as ProblemDetail | null)?.detail
  } catch {
    return undefined
  }
}
