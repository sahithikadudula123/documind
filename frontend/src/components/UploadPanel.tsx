import { useEffect, useRef, useState, type DragEvent } from 'react'
import { ApiError, uploadDocument } from '../api/client'
import type { IngestResult } from '../api/types'
import { useElapsedSeconds } from '../hooks/useElapsedSeconds'
import './UploadPanel.css'

/** Matches spring.servlet.multipart.max-file-size in the backend. */
const MAX_FILE_BYTES = 10 * 1024 * 1024

type State =
  | { status: 'idle' }
  | { status: 'uploading'; fileName: string }
  | { status: 'done'; result: IngestResult }
  | { status: 'cancelled' }
  | { status: 'error'; message: string }

export function UploadPanel() {
  const [state, setState] = useState<State>({ status: 'idle' })
  const [dragging, setDragging] = useState(false)
  const request = useRef<AbortController | null>(null)
  const input = useRef<HTMLInputElement>(null)
  const uploading = state.status === 'uploading'
  const wasUploading = useRef(false)

  useEffect(() => () => request.current?.abort(), [])

  // The Cancel button and the disabled input both drop focus; give it back.
  useEffect(() => {
    if (wasUploading.current && !uploading) {
      if (document.activeElement === document.body) input.current?.focus()
    }
    wasUploading.current = uploading
  }, [uploading])

  // A file dropped outside the drop zone would otherwise replace the page.
  useEffect(() => {
    function block(event: globalThis.DragEvent) {
      if (event.defaultPrevented) return // the drop zone handled it
      if (!event.dataTransfer?.types.includes('Files')) return
      event.preventDefault()
      event.dataTransfer.dropEffect = 'none'
    }
    window.addEventListener('dragover', block)
    window.addEventListener('drop', block)
    return () => {
      window.removeEventListener('dragover', block)
      window.removeEventListener('drop', block)
    }
  }, [])

  async function upload(files: File[]) {
    if (uploading || files.length === 0) return
    const problem = validate(files)
    if (problem) {
      setState({ status: 'error', message: problem })
      return
    }

    const [file] = files
    const controller = new AbortController()
    request.current = controller
    setState({ status: 'uploading', fileName: file.name })
    try {
      const result = await uploadDocument(file, { signal: controller.signal })
      setState({ status: 'done', result })
    } catch (error) {
      setState(failure(error))
    }
  }

  function handleDragOver(event: DragEvent) {
    if (!event.dataTransfer.types.includes('Files')) return
    event.preventDefault()
    event.dataTransfer.dropEffect = uploading ? 'none' : 'copy'
    setDragging(!uploading)
  }

  function handleDragLeave(event: DragEvent) {
    // Moving onto a child also fires dragleave.
    if (!event.currentTarget.contains(event.relatedTarget as Node | null)) {
      setDragging(false)
    }
  }

  function handleDrop(event: DragEvent) {
    event.preventDefault()
    setDragging(false)
    void upload([...event.dataTransfer.files])
  }

  return (
    <section className="panel" aria-labelledby="upload-heading">
      <h2 id="upload-heading">Add a document</h2>

      <div
        className={dragging ? 'drop-zone dragging' : 'drop-zone'}
        data-testid="drop-zone"
        onDragOver={handleDragOver}
        onDragLeave={handleDragLeave}
        onDrop={handleDrop}
      >
        <input
          ref={input}
          id="pdf-file"
          className="visually-hidden"
          type="file"
          accept="application/pdf,.pdf"
          aria-describedby="pdf-hint"
          disabled={uploading}
          onChange={(event) => {
            const files = [...(event.target.files ?? [])]
            // Reset, so choosing the same file again still fires a change.
            event.target.value = ''
            void upload(files)
          }}
        />
        <label className="button" htmlFor="pdf-file">
          Choose a PDF
        </label>
        <p id="pdf-hint" className="muted">
          or drop it here (up to 10 MB)
        </p>
      </div>

      {/* Always rendered, so screen readers notice when its content changes. */}
      <div role="status">
        {state.status === 'uploading' && (
          <UploadProgress fileName={state.fileName} />
        )}
        {state.status === 'done' && <UploadResult result={state.result} />}
        {state.status === 'cancelled' && (
          <p className="outcome">
            Upload cancelled. The server may still finish saving the document.
          </p>
        )}
      </div>
      {state.status === 'uploading' && (
        <button
          type="button"
          className="button secondary"
          onClick={() => request.current?.abort()}
        >
          Cancel
        </button>
      )}
      {state.status === 'error' && (
        <p className="outcome error" role="alert">
          {state.message}
        </p>
      )}
    </section>
  )
}

function UploadProgress({ fileName }: { fileName: string }) {
  const seconds = useElapsedSeconds()
  return (
    <p className="outcome">
      <span className="spinner" aria-hidden="true" />
      Processing {fileName}…
      {/* Hidden from screen readers so it isn't announced every second. */}
      <span className="muted" aria-hidden="true">
        {' '}
        {seconds} s
      </span>
    </p>
  )
}

function UploadResult({ result }: { result: IngestResult }) {
  return (
    <div className="outcome">
      <p>Document added. You can now ask about it.</p>
      <dl className="result">
        <dt>File</dt>
        <dd>{result.fileName}</dd>
        <dt>Pages</dt>
        <dd>{result.pages}</dd>
        <dt>Chunks</dt>
        <dd>{result.chunks}</dd>
      </dl>
    </div>
  )
}

/** Returns why the files can't be uploaded, or null if they can. */
function validate(files: File[]): string | null {
  if (files.length > 1) return 'Please add one PDF at a time.'
  const [file] = files
  const isPdf =
    file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf')
  if (!isPdf) return 'Please choose a PDF file.'
  if (file.size > MAX_FILE_BYTES) {
    return 'That file is too large. The limit is 10 MB.'
  }
  return null
}

function failure(error: unknown): State {
  if (!(error instanceof ApiError)) {
    return { status: 'error', message: 'Something went wrong.' }
  }
  if (error.kind === 'cancelled') return { status: 'cancelled' }
  if (error.kind === 'timeout') {
    return {
      status: 'error',
      message: `${error.message}. The server may still finish saving the document.`,
    }
  }
  return { status: 'error', message: error.message }
}
