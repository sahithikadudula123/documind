import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, askQuestion, listDocuments, uploadDocument } from './api/client'
import App from './App'

// Keep the real ApiError; only the network calls are faked.
vi.mock('./api/client', async (importOriginal) => ({
  ...(await importOriginal<typeof import('./api/client')>()),
  listDocuments: vi.fn(),
  uploadDocument: vi.fn(),
  askQuestion: vi.fn(),
}))

const listMock = vi.mocked(listDocuments)
const uploadMock = vi.mocked(uploadDocument)
const askMock = vi.mocked(askQuestion)

afterEach(() => {
  vi.resetAllMocks()
})

const handbook = { fileName: 'handbook.pdf', chunks: 12 }

function question() {
  return screen.getByLabelText('Your question')
}

describe('App', () => {
  it('shows both panels', async () => {
    listMock.mockResolvedValue([handbook])
    render(<App />)

    expect(screen.getByRole('heading', { name: 'DocuMind' })).toBeVisible()
    expect(screen.getByRole('region', { name: 'Add a document' })).toBeVisible()
    expect(
      screen.getByRole('region', { name: 'Ask a question' }),
    ).toBeVisible()
    await screen.findByText('handbook.pdf')
  })

  it('loads the documents on start and lets you ask', async () => {
    listMock.mockResolvedValue([handbook])
    render(<App />)

    const list = await screen.findByRole('list', { name: 'Your documents' })
    expect(within(list).getByText('handbook.pdf')).toBeInTheDocument()
    expect(within(list).getByText('12 chunks')).toBeInTheDocument()
    expect(question()).toBeEnabled()
    expect(screen.queryByText('Upload a PDF first')).not.toBeInTheDocument()
  })

  it('asks to upload a PDF first when nothing is stored', async () => {
    listMock.mockResolvedValue([])
    render(<App />)

    expect(await screen.findByText('Upload a PDF first')).toBeInTheDocument()
    expect(screen.getByText('No documents yet.')).toBeInTheDocument()
    expect(question()).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Send' })).toBeDisabled()
  })

  it('does not block asking while the list is loading', () => {
    listMock.mockReturnValue(new Promise(() => {}))
    render(<App />)

    expect(screen.getByText('Loading…')).toBeInTheDocument()
    expect(question()).toBeEnabled()
  })

  it('refreshes the list after an upload and then allows asking', async () => {
    listMock.mockResolvedValueOnce([]).mockResolvedValue([handbook])
    uploadMock.mockResolvedValue({ ...handbook, pages: 3 })
    askMock.mockResolvedValue({ answer: 'Twenty days.', sources: [] })
    const user = userEvent.setup({ applyAccept: false })
    render(<App />)
    await screen.findByText('Upload a PDF first')

    await user.upload(
      screen.getByLabelText('Choose a PDF'),
      new File(['%PDF-1.7'], 'handbook.pdf', { type: 'application/pdf' }),
    )

    const list = await screen.findByRole('list', { name: 'Your documents' })
    expect(within(list).getByText('handbook.pdf')).toBeInTheDocument()
    expect(listMock).toHaveBeenCalledTimes(2)
    expect(screen.queryByText('Upload a PDF first')).not.toBeInTheDocument()

    await user.type(question(), 'How much leave?{Enter}')
    expect(await screen.findByText('Twenty days.')).toBeInTheDocument()
  })

  it('keeps chat usable and offers a retry when the list fails to load', async () => {
    listMock
      .mockRejectedValueOnce(new ApiError('network', 'Server unreachable.'))
      .mockResolvedValue([handbook])
    const user = userEvent.setup()
    render(<App />)

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Server unreachable.',
    )
    expect(question()).toBeEnabled()

    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText('handbook.pdf')).toBeInTheDocument()
    expect(screen.queryByText('Server unreachable.')).not.toBeInTheDocument()
  })

  it('keeps the last list when a refresh fails', async () => {
    listMock
      .mockResolvedValueOnce([handbook])
      .mockRejectedValue(new ApiError('network', 'Server unreachable.'))
    uploadMock.mockResolvedValue({ ...handbook, pages: 3 })
    const user = userEvent.setup({ applyAccept: false })
    render(<App />)
    await screen.findByText('handbook.pdf')

    await user.upload(
      screen.getByLabelText('Choose a PDF'),
      new File(['%PDF-1.7'], 'handbook.pdf', { type: 'application/pdf' }),
    )

    expect(await screen.findByText('Server unreachable.')).toBeInTheDocument()
    expect(screen.getByText('handbook.pdf', { selector: 'span' })).toBeInTheDocument()
    expect(question()).toBeEnabled()
  })
})
