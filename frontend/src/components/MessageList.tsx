import { useEffect, useRef } from 'react'
import type { ChatResponse } from '../api/types'
import { SourceCard } from './SourceCard'

export type Message =
  | { id: number; role: 'user'; text: string }
  | ({ id: number; role: 'assistant' } & ChatResponse)

/** The backend's exact reply when the documents don't hold the answer. */
const NO_ANSWER = "I don't know"

export function MessageList({ messages }: { messages: Message[] }) {
  const log = useRef<HTMLDivElement>(null)

  // Show the new message from its start: an answer plus sources can be tall.
  useEffect(() => {
    const element = log.current
    const newest = element?.querySelector<HTMLElement>('.message:last-child')
    if (element && newest) element.scrollTop = newest.offsetTop
  }, [messages])

  return (
    // Focusable so that keyboard users can scroll it.
    <div
      ref={log}
      className="message-log"
      role="log"
      aria-label="Conversation"
      tabIndex={0}
    >
      {messages.length === 0 && <p className="muted">No questions yet.</p>}
      <ol>
        {messages.map((message) =>
          message.role === 'user' ? (
            <li key={message.id} className="message question">
              <p className="speaker">You</p>
              <p className="text">{message.text}</p>
            </li>
          ) : (
            <Answer key={message.id} {...message} />
          ),
        )}
      </ol>
    </div>
  )
}

function Answer({ answer, sources }: ChatResponse) {
  const unknown = answer === NO_ANSWER && sources.length === 0
  return (
    <li className={unknown ? 'message answer unknown' : 'message answer'}>
      <p className="speaker">DocuMind</p>
      <p className="text">{answer}</p>
      {unknown && (
        <p className="muted">
          Nothing in your documents answered this. Try rephrasing, or add a
          relevant PDF.
        </p>
      )}
      {sources.length > 0 && (
        <>
          <h3>Retrieved passages</h3>
          <ul className="sources">
            {sources.map((source, index) => (
              <SourceCard key={index} source={source} />
            ))}
          </ul>
        </>
      )}
    </li>
  )
}
