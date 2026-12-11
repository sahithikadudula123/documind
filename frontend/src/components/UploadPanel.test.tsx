import { act, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ComponentProps } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, uploadDocument } from '../api/client'
import { UploadPanel } from './UploadPanel'

// Keep the real ApiError; only the network call is faked.
vi.mock('../api/client', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../api/client')>()),
  uploadDocument: vi.fn(),
}))

const uploadMock = vi.mocked(uploadDocument)

afterEach(() => {
  uploadMock.mockReset()
  vi.useRealTimers()
})

function pdf(name = 'guide.pdf') {
  return new File(['%PDF-1.7'], name, { type: 'application/pdf' })
}

const result = { fileName: 'guide.pdf', pages: 3, chunks: 7 }

/** Stays pending until aborted, then rejects the way the real client does. */
function hang() {
  uploadMock.mockImplementation(
    (_file, options) =>
      new Promise((_resolve, reject) => {
        options?.signal?.addEventListener('abort', () =>
          reject(new ApiError('cancelled', 'Request cancelled.')),
        )
      }),
  )
}

function setup(props: Partial<ComponentProps<typeof UploadPanel>> = {}) {
  // applyAccept off, so we can check our own file type validation.
  const user = userEvent.setup({ applyAccept: false })
  const view = render(
    <UploadPanel
      documents={[]}
      documentsError={null}
      onStoredChange={() => {}}
      {...props}
    />,
  )
  const input = screen.getByLabelText('Choose a PDF')
  return { user, input, ...view }
}

function drop(files: File[]) {
  fireEvent.drop(screen.getByTestId('drop-zone'), {
    dataTransfer: { files, types: ['Files'] },
  })
}

describe('UploadPanel', () => {
  it('uploads a chosen PDF and shows the result', async () => {
    uploadMock.mockResolvedValue(result)
    const { user, input } = setup()
    const file = pdf()

    await user.upload(input, file)

    expect(uploadMock).toHaveBeenCalledWith(file, expect.anything())
    expect(await screen.findByText('Document added', { exact: false }))
    expect(screen.getByText('guide.pdf')).toBeInTheDocument()
    expect(screen.getByText('Pages').nextSibling).toHaveTextContent('3')
    expect(screen.getByText('Chunks').nextSibling).toHaveTextContent('7')
  })

  it('uploads a dropped PDF', async () => {
    uploadMock.mockResolvedValue(result)
    setup()

    drop([pdf()])

    expect(await screen.findByText('guide.pdf')).toBeInTheDocument()
    expect(uploadMock).toHaveBeenCalledOnce()
  })

  it('can upload the same file twice', async () => {
    uploadMock.mockResolvedValue(result)
    const { user, input } = setup()
    const file = pdf()

    await user.upload(input, file)
    await user.upload(input, file)

    expect(uploadMock).toHaveBeenCalledTimes(2)
  })

  it('rejects a file that is not a PDF', async () => {
    const { user, input } = setup()

    await user.upload(input, new File(['hi'], 'notes.txt', { type: 'text/plain' }))

    expect(screen.getByRole('alert')).toHaveTextContent('Please choose a PDF file.')
    expect(uploadMock).not.toHaveBeenCalled()
  })

  it('rejects a file over 10 MB', async () => {
    const { user, input } = setup()
    const big = pdf()
    Object.defineProperty(big, 'size', { value: 10 * 1024 * 1024 + 1 })

    await user.upload(input, big)

    expect(screen.getByRole('alert')).toHaveTextContent('The limit is 10 MB.')
    expect(uploadMock).not.toHaveBeenCalled()
  })

  it('rejects several dropped files', () => {
    setup()

    drop([pdf('a.pdf'), pdf('b.pdf')])

    expect(screen.getByRole('alert')).toHaveTextContent('one PDF at a time')
    expect(uploadMock).not.toHaveBeenCalled()
  })

  it('shows progress and ignores further files while uploading', () => {
    vi.useFakeTimers()
    hang()
    const { input } = setup()

    drop([pdf()])

    expect(screen.getByRole('status')).toHaveTextContent('Processing guide.pdf… 0 s')
    expect(input).toBeDisabled()
    act(() => vi.advanceTimersByTime(12_000))
    expect(screen.getByRole('status')).toHaveTextContent('12 s')
    drop([pdf('other.pdf')])
    expect(uploadMock).toHaveBeenCalledOnce()
  })

  it('cancels an upload and returns focus to the file input', async () => {
    hang()
    const { user, input } = setup()
    await user.upload(input, pdf())

    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.getByRole('status')).toHaveTextContent(
      'Upload cancelled. The server may still finish saving the document.',
    )
    expect(screen.queryByRole('button', { name: 'Cancel' })).not.toBeInTheDocument()
    expect(input).toBeEnabled()
    expect(input).toHaveFocus()
  })

  it.each([
    [
      new ApiError('timeout', 'The request took too long'),
      'The request took too long. The server may still finish saving the document.',
    ],
    [
      new ApiError('http', 'The uploaded file is not a PDF.', 400),
      'The uploaded file is not a PDF.',
    ],
  ])('shows an upload error: %s', async (error, message) => {
    uploadMock.mockRejectedValue(error)
    const { user, input } = setup()

    await user.upload(input, pdf())

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(input).toBeEnabled()
  })

  it('aborts the upload when removed from the page', () => {
    hang()
    const { unmount } = setup()
    drop([pdf()])

    unmount()

    expect(uploadMock.mock.calls[0][1]?.signal?.aborted).toBe(true)
  })

  it('stops a file dropped outside the drop zone from opening', () => {
    setup()
    const event = new Event('drop', { bubbles: true, cancelable: true })
    Object.defineProperty(event, 'dataTransfer', {
      value: { types: ['Files'] },
    })

    document.body.dispatchEvent(event)

    expect(event.defaultPrevented).toBe(true)
    expect(uploadMock).not.toHaveBeenCalled()
  })

  describe('documents list', () => {
    it('shows a loading message until the list arrives', () => {
      setup({ documents: null })

      expect(screen.getByText('Loading…')).toBeInTheDocument()
    })

    it('says when there are no documents', () => {
      setup({ documents: [] })

      expect(screen.getByText('No documents yet.')).toBeInTheDocument()
    })

    it('lists each document with its chunk count', () => {
      setup({
        documents: [
          { fileName: 'a.pdf', chunks: 7 },
          { fileName: 'b.pdf', chunks: 1 },
        ],
      })

      const list = screen.getByRole('list', { name: 'Your documents' })
      const items = within(list).getAllByRole('listitem')
      expect(items).toHaveLength(2)
      expect(items[0]).toHaveTextContent('a.pdf7 chunks')
      expect(items[1]).toHaveTextContent('b.pdf1 chunk')
    })

    it('offers a retry when the list failed to load', async () => {
      const onStoredChange = vi.fn()
      const { user } = setup({
        documents: null,
        documentsError: "Couldn't load your documents.",
        onStoredChange,
      })

      expect(screen.getByRole('alert')).toHaveTextContent(
        "Couldn't load your documents.",
      )
      await user.click(screen.getByRole('button', { name: 'Try again' }))

      expect(onStoredChange).toHaveBeenCalledOnce()
    })

    it('asks for a refresh after a successful upload', async () => {
      uploadMock.mockResolvedValue(result)
      const onStoredChange = vi.fn()
      const { user, input } = setup({ onStoredChange })

      await user.upload(input, pdf())

      await screen.findByText('Document added', { exact: false })
      expect(onStoredChange).toHaveBeenCalledOnce()
    })

    it('asks for a refresh after a cancelled upload, which may have saved', async () => {
      hang()
      const onStoredChange = vi.fn()
      const { user, input } = setup({ onStoredChange })

      await user.upload(input, pdf())
      await user.click(screen.getByRole('button', { name: 'Cancel' }))

      await screen.findByText('Upload cancelled', { exact: false })
      expect(onStoredChange).toHaveBeenCalledOnce()
    })

    it('does not refresh when the file was rejected before upload', async () => {
      const onStoredChange = vi.fn()
      const { user, input } = setup({ onStoredChange })

      await user.upload(
        input,
        new File(['hi'], 'notes.txt', { type: 'text/plain' }),
      )

      expect(onStoredChange).not.toHaveBeenCalled()
    })

    it('does not refresh when the server rejected the file', async () => {
      uploadMock.mockRejectedValue(new ApiError('http', 'Not a PDF.', 400))
      const onStoredChange = vi.fn()
      const { user, input } = setup({ onStoredChange })

      await user.upload(input, pdf())

      await screen.findByText('Not a PDF.')
      expect(onStoredChange).not.toHaveBeenCalled()
    })
  })
})
