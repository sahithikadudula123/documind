import { useCallback, useEffect, useRef, useState } from 'react'
import { ApiError, listDocuments } from '../api/client'
import type { StoredDocument } from '../api/types'

export interface DocumentsState {
  /** `null` until the first load succeeds. */
  documents: StoredDocument[] | null
  /** Why the latest load failed. Cleared by the next successful one. */
  error: string | null
  refresh: () => void
}

type Outcome =
  | { documents: StoredDocument[]; error: null }
  | { documents: null; error: string }

async function load(signal: AbortSignal): Promise<Outcome> {
  try {
    return { documents: await listDocuments({ signal }), error: null }
  } catch (caught) {
    const error =
      caught instanceof ApiError
        ? caught.message
        : "Couldn't load your documents."
    return { documents: null, error }
  }
}

/** Loads the stored documents on mount, and again whenever `refresh` is called. */
export function useDocuments(): DocumentsState {
  const [documents, setDocuments] = useState<StoredDocument[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const request = useRef<AbortController | null>(null)

  const start = useCallback(() => {
    // Only the latest request may update the list.
    request.current?.abort()
    const controller = new AbortController()
    request.current = controller
    return load(controller.signal).then((outcome) => {
      if (controller.signal.aborted) return
      // A failed load keeps showing the last list we had.
      if (outcome.documents) setDocuments(outcome.documents)
      setError(outcome.error)
    })
  }, [])

  useEffect(() => {
    void start()
    return () => request.current?.abort()
  }, [start])

  return { documents, error, refresh: () => void start() }
}
