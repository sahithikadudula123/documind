import './App.css'
import { ChatPanel } from './components/ChatPanel'
import { UploadPanel } from './components/UploadPanel'
import { useDocuments } from './hooks/useDocuments'

function App() {
  const { documents, error, refresh } = useDocuments()

  return (
    <div className="app">
      <header>
        <h1>DocuMind</h1>
        <p className="muted">Ask questions about your PDF documents.</p>
      </header>
      <main className="layout">
        <UploadPanel
          documents={documents}
          documentsError={error}
          onStoredChange={refresh}
        />
        {/* Only an empty list blocks asking: while loading, or if loading failed, we can't tell. */}
        <ChatPanel noDocuments={documents?.length === 0} />
      </main>
    </div>
  )
}

export default App
