import type { Source } from '../api/types'

export function SourceCard({ source }: { source: Source }) {
  return (
    <li className="source">
      <p className="source-title">
        <strong>{source.fileName ?? 'Unknown document'}</strong>
        {source.page !== null && (
          <span className="muted"> · Page {source.page}</span>
        )}
      </p>
      <p className="source-snippet muted">{source.snippet}</p>
    </li>
  )
}
