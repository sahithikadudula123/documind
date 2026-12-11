import { useEffect, useRef, useState, type KeyboardEvent } from 'react'
import { ApiError, askQuestion } from '../api/client'
import { useElapsedSeconds } from '../hooks/useElapsedSeconds'
import { MessageList, type Message } from './MessageList'
import './ChatPanel.css'

/** Why the last question got no answer. */
type Problem = { kind: 'cancelled' } | { kind: 'error'; message: string }

export function ChatPanel({ noDocuments = false }: { noDocuments?: boolean }) {
  const [messages, setMessages] = useState<Message[]>([])
  const [draft, setDraft] = useState('')
  const [pending, setPending] = useState(false)
  const [problem, setProblem] = useState<Problem | null>(null)
  const request = useRef<AbortController | null>(null)
  const input = useRef<HTMLTextAreaElement>(null)
  const wasPending = useRef(false)
  const nextId = useRef(0)

  useEffect(() => () => request.current?.abort(), [])

  // The Cancel button disappears when the wait ends; don't lose focus with it.
  useEffect(() => {
    if (wasPending.current && !pending) {
      if (document.activeElement === document.body) input.current?.focus()
    }
    wasPending.current = pending
  }, [pending])

  function add(message: Message) {
    setMessages((current) => [...current, message])
  }

  async function send() {
    const question = draft.trim()
    if (!question || pending || noDocuments) return

    const controller = new AbortController()
    request.current = controller
    setDraft('')
    setProblem(null)
    setPending(true)
    add({ id: nextId.current++, role: 'user', text: question })
    // Clicking Send disables the button, which would drop focus.
    input.current?.focus()

    try {
      const response = await askQuestion(question, {
        signal: controller.signal,
      })
      add({ id: nextId.current++, role: 'assistant', ...response })
    } catch (error) {
      setProblem(toProblem(error))
      // Offer the question again, unless a new one is already being typed.
      setDraft((current) => current || question)
    } finally {
      setPending(false)
    }
  }

  function handleKeyDown(event: KeyboardEvent<HTMLTextAreaElement>) {
    // isComposing: Enter is confirming an IME candidate, not sending.
    if (event.key !== 'Enter' || event.shiftKey) return
    if (event.nativeEvent.isComposing) return
    event.preventDefault()
    void send()
  }

  return (
    <section className="panel" aria-labelledby="chat-heading">
      <h2 id="chat-heading">Ask a question</h2>
      <p className="muted">
        Each question is answered on its own, without the earlier ones.
      </p>

      <MessageList messages={messages} />

      {/* Always rendered, so screen readers notice when its content changes. */}
      <div role="status">
        {pending && <PendingAnswer />}
        {problem?.kind === 'cancelled' && (
          <p className="outcome">
            Question cancelled. The server may still be working on it, so the
            next answer could be slower.
          </p>
        )}
      </div>
      {pending && (
        <button
          type="button"
          className="button secondary"
          onClick={() => request.current?.abort()}
        >
          Cancel
        </button>
      )}
      {problem?.kind === 'error' && (
        <p className="outcome error" role="alert">
          {problem.message}
        </p>
      )}

      <form
        className="composer"
        onSubmit={(event) => {
          event.preventDefault()
          void send()
        }}
      >
        <label htmlFor="question">Your question</label>
        <textarea
          ref={input}
          id="question"
          rows={3}
          value={draft}
          disabled={noDocuments}
          aria-describedby={noDocuments ? 'no-documents' : 'question-hint'}
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={handleKeyDown}
        />
        <div className="composer-actions">
          {noDocuments ? (
            <p id="no-documents">Upload a PDF first</p>
          ) : (
            <p id="question-hint" className="muted">
              Enter to send, Shift+Enter for a new line
            </p>
          )}
          <button
            type="submit"
            className="button"
            disabled={noDocuments || pending || !draft.trim()}
          >
            Send
          </button>
        </div>
      </form>
    </section>
  )
}

function PendingAnswer() {
  const seconds = useElapsedSeconds()
  return (
    <p className="outcome">
      <span className="spinner" aria-hidden="true" />
      Thinking… this can take up to a minute.
      {/* Hidden from screen readers so it isn't announced every second. */}
      <span className="muted" aria-hidden="true">
        {' '}
        {seconds} s
      </span>
    </p>
  )
}

function toProblem(error: unknown): Problem {
  if (!(error instanceof ApiError)) {
    return { kind: 'error', message: 'Something went wrong.' }
  }
  if (error.kind === 'cancelled') return { kind: 'cancelled' }
  return { kind: 'error', message: error.message }
}
