// These mirror the backend's response records.

export interface IngestResult {
  fileName: string
  pages: number
  chunks: number
}

export interface Source {
  fileName: string | null
  page: number | null
  snippet: string
}

export interface ChatResponse {
  answer: string
  sources: Source[]
}

/** RFC 9457 error body. Only the fields the UI reads. */
export interface ProblemDetail {
  title?: string
  detail?: string
}

/** One entry of GET /api/documents. */
export interface StoredDocument {
  fileName: string
  chunks: number
}
