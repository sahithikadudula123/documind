import './App.css'
import { ChatPanel } from './components/ChatPanel'
import { UploadPanel } from './components/UploadPanel'

function App() {
  return (
    <div className="app">
      <header>
        <h1>DocuMind</h1>
        <p className="muted">Ask questions about your PDF documents.</p>
      </header>
      <main className="layout">
        <UploadPanel />
        <ChatPanel />
      </main>
    </div>
  )
}

export default App
