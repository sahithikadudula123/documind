import { act, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, askQuestion } from '../api/client'
import type { ChatResponse } from '../api/types'
import { ChatPanel } from './ChatPanel'

// Keep the real ApiError; only the network call is faked.
vi.mock('../api/client', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../api/client')>()),
  askQuestion: vi.fn(),
}))

const askMock = vi.mocked(askQuestion)

afterEach(() => {
  askMock.mockReset()
  vi.useRealTimers()
})

const response: ChatResponse = {
  answer: 'Twenty days.',
  sources: [
    { fileName: 'handbook.pdf', page: 4, snippet: 'Staff get twenty days...' },
    { fileName: null, page: null, snippet: 'Leave is paid.' },
  ],
}

/** Stays pending until aborted, then rejects the way the real client does. */
function hang() {
  askMock.mockImplementation(
    (_question, options) =>
      new Promise((_resolve, reject) => {
        options?.signal?.addEventListener('abort', () =>
          reject(new ApiError('cancelled', 'Request cancelled.')),
        )
      }),
  )
}

function setup(props: { noDocuments?: boolean } = {}) {
  const user = userEvent.setup()
  const view = render(<ChatPanel {...props} />)
  const input = screen.getByLabelText('Your question')
  const send = screen.getByRole('button', { name: 'Send' })
  const log = screen.getByRole('log')
  return { user, input, send, log, ...view }
}

describe('ChatPanel', () => {
  it('sends the question and shows the answer with its sources', async () => {
    askMock.mockResolvedValue(response)
    const { user, input, send, log } = setup()

    await user.type(input, '  How much leave?  ')
    await user.click(send)

    expect(askMock).toHaveBeenCalledWith('How much leave?', expect.anything())
    expect(within(log).getByText('How much leave?')).toBeInTheDocument()
    expect(within(log).getByText('Twenty days.')).toBeInTheDocument()
    const [first, second] = within(log)
      .getAllByRole('listitem')
      .filter((item) => item.className === 'source')
    expect(first).toHaveTextContent('handbook.pdf · Page 4')
    expect(first).toHaveTextContent('Staff get twenty days...')
    expect(second).toHaveTextContent('Unknown document')
    expect(second).not.toHaveTextContent('Page')
    expect(input).toHaveValue('')
    expect(input).toHaveFocus()
  })

  it('sends on Enter and adds a line on Shift+Enter', async () => {
    askMock.mockResolvedValue(response)
    const { user, input } = setup()

    await user.type(input, 'one{Shift>}{Enter}{/Shift}two')
    expect(askMock).not.toHaveBeenCalled()
    await user.type(input, '{Enter}')

    expect(askMock).toHaveBeenCalledWith('one\ntwo', expect.anything())
  })

  it('does not send while an input method is composing', () => {
    const { input } = setup()
    fireEvent.change(input, { target: { value: 'にほん' } })

    fireEvent.keyDown(input, { key: 'Enter', isComposing: true })

    expect(askMock).not.toHaveBeenCalled()
  })

  it('does not send a blank question', async () => {
    const { user, input, send } = setup()

    await user.type(input, '   {Enter}')

    expect(send).toBeDisabled()
    expect(askMock).not.toHaveBeenCalled()
  })

  it('marks an "I don\'t know" answer and shows no sources', async () => {
    askMock.mockResolvedValue({ answer: "I don't know", sources: [] })
    const { user, input, log } = setup()

    await user.type(input, 'Who won?{Enter}')

    expect(within(log).getByText("I don't know").closest('li')).toHaveClass(
      'unknown',
    )
    expect(log).toHaveTextContent('Nothing in your documents answered this.')
    expect(log).not.toHaveTextContent('Retrieved passages')
  })

  it('shows the wait and allows only one question at a time', () => {
    vi.useFakeTimers()
    hang()
    const { input, send } = setup()

    fireEvent.change(input, { target: { value: 'First?' } })
    fireEvent.click(send)
    fireEvent.change(input, { target: { value: 'Second?' } })
    fireEvent.keyDown(input, { key: 'Enter' })

    expect(askMock).toHaveBeenCalledOnce()
    expect(send).toBeDisabled()
    expect(input).toHaveValue('Second?')
    act(() => vi.advanceTimersByTime(30_000))
    expect(screen.getByRole('status')).toHaveTextContent('Thinking…')
    expect(screen.getByRole('status')).toHaveTextContent('30 s')
  })

  it('cancels, restoring the question and focus', async () => {
    hang()
    const { user, input } = setup()
    await user.type(input, 'Slow one?{Enter}')

    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.getByRole('status')).toHaveTextContent('Question cancelled.')
    expect(screen.queryByRole('button', { name: 'Cancel' })).toBeNull()
    expect(input).toHaveValue('Slow one?')
    expect(input).toHaveFocus()
  })

  it('keeps a newly typed question when the old one fails', async () => {
    hang()
    const { user, input } = setup()
    await user.type(input, 'Old?{Enter}')
    await user.type(input, 'New?')

    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(input).toHaveValue('New?')
  })

  it.each([
    new ApiError('timeout', 'The request took too long'),
    new ApiError('http', 'The chat model is unavailable.', 503),
  ])('shows an error and clears it on retry: %s', async (error) => {
    askMock.mockRejectedValueOnce(error).mockResolvedValueOnce(response)
    const { user, input, send } = setup()

    await user.type(input, 'Why?{Enter}')
    expect(screen.getByRole('alert')).toHaveTextContent(error.message)
    expect(input).toHaveValue('Why?')
    await user.click(send)

    expect(screen.queryByRole('alert')).toBeNull()
    expect(screen.getByText('Twenty days.')).toBeInTheDocument()
  })

  it('aborts the request when removed from the page', async () => {
    hang()
    const { user, input, unmount } = setup()
    await user.type(input, 'Why?{Enter}')

    unmount()

    expect(askMock.mock.calls[0][1]?.signal?.aborted).toBe(true)
  })

  describe('with no documents', () => {
    it('says to upload a PDF first and disables asking', () => {
      const { input, send } = setup({ noDocuments: true })

      expect(screen.getByText('Upload a PDF first')).toBeInTheDocument()
      expect(input).toBeDisabled()
      expect(send).toBeDisabled()
      expect(input).toHaveAccessibleDescription('Upload a PDF first')
    })

    it('does not send on Enter', async () => {
      const { user, input } = setup({ noDocuments: true })

      await user.type(input, 'Hello{Enter}')

      expect(askMock).not.toHaveBeenCalled()
    })

    it('shows the usual hint when there are documents', () => {
      const { input } = setup()

      expect(screen.queryByText('Upload a PDF first')).not.toBeInTheDocument()
      expect(input).toBeEnabled()
    })
  })
})
