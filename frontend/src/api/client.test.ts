import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  ApiError,
  REQUEST_TIMEOUT_MS,
  LIST_TIMEOUT_MS,
  askQuestion,
  listDocuments,
  uploadDocument,
} from './client'

const fetchMock = vi.fn<typeof fetch>()

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock)
})

afterEach(() => {
  fetchMock.mockReset()
  vi.unstubAllGlobals()
  vi.useRealTimers()
})

const pdf = new File(['%PDF-1.7'], 'guide.pdf', { type: 'application/pdf' })

function respond(status: number, body: unknown) {
  const text = typeof body === 'string' ? body : JSON.stringify(body)
  fetchMock.mockResolvedValue(new Response(text, { status }))
}

/** Never answers; rejects when aborted, as the real fetch does. */
function hang() {
  fetchMock.mockImplementation(
    (_url, init) =>
      new Promise((_resolve, reject) => {
        const abort = () => reject(new DOMException('Aborted', 'AbortError'))
        if (init?.signal?.aborted) abort()
        init?.signal?.addEventListener('abort', abort)
      }),
  )
}

describe('uploadDocument', () => {
  it('posts the file as multipart field "file"', async () => {
    const result = { fileName: 'guide.pdf', pages: 2, chunks: 5 }
    respond(201, result)

    await expect(uploadDocument(pdf)).resolves.toEqual(result)

    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/documents')
    expect(init?.method).toBe('POST')
    expect(init?.headers).toBeUndefined()
    const sent = (init?.body as FormData).get('file') as File
    expect(sent.name).toBe('guide.pdf')
  })

  it('shows the backend detail for a 400', async () => {
    respond(400, { detail: 'The uploaded file is not a PDF.' })

    await expect(uploadDocument(pdf)).rejects.toMatchObject({
      kind: 'http',
      status: 400,
      message: 'The uploaded file is not a PDF.',
    })
  })

  it('explains the size limit for a 413', async () => {
    respond(413, { detail: 'Maximum upload size exceeded' })

    await expect(uploadDocument(pdf)).rejects.toThrow('The limit is 10 MB.')
  })
})

describe('askQuestion', () => {
  it('posts the question as JSON', async () => {
    const answer = { answer: 'Forty-two.', sources: [] }
    respond(200, answer)

    await expect(askQuestion('Why?')).resolves.toEqual(answer)

    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/chat')
    expect(init?.headers).toEqual({ 'Content-Type': 'application/json' })
    expect(init?.body).toBe('{"question":"Why?"}')
  })

  it.each([
    [400, { detail: 'Invalid request content.' }, 'Please enter a question.'],
    [
      503,
      { detail: 'The chat model is unavailable.' },
      'The chat model is unavailable. Check that Ollama and Postgres are running.',
    ],
    [502, '', "Can't reach the DocuMind server"],
    [500, '', "Can't reach the DocuMind server"],
    [500, { error: 'Internal Server Error' }, 'Something went wrong (status 500).'],
    [404, '<html>', 'Something went wrong (status 404).'],
    [200, '<html>', 'The server sent an unexpected response.'],
  ])('turns a %i response into a friendly message', async (status, body, message) => {
    respond(status, body)

    const error = await askQuestion('Why?').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).message).toContain(message)
  })

  it('reports a network failure', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))

    await expect(askQuestion('Why?')).rejects.toMatchObject({
      kind: 'network',
    })
  })
})

describe('listDocuments', () => {
  it('gets the stored documents', async () => {
    const stored = [{ fileName: 'a.pdf', chunks: 3 }]
    respond(200, stored)

    await expect(listDocuments()).resolves.toEqual(stored)

    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/documents')
    expect(init?.method).toBe('GET')
    expect(init?.body).toBeUndefined()
  })

  it('explains a 503 from the backend', async () => {
    respond(503, { detail: 'Could not read the stored documents.' })

    await expect(listDocuments()).rejects.toThrow(
      'Could not read the stored documents. Check that Ollama and Postgres are running.',
    )
  })

  it('gives up sooner than an upload does', async () => {
    vi.useFakeTimers()
    hang()
    const error = listDocuments().catch((e: unknown) => e)

    await vi.advanceTimersByTimeAsync(LIST_TIMEOUT_MS)

    await expect(error).resolves.toMatchObject({ kind: 'timeout' })
  })
})

describe('timeout and cancel', () => {
  it.each([
    ['chat', () => askQuestion('Why?')],
    ['upload', () => uploadDocument(pdf)],
  ])('gives up on %s after the timeout', async (_name, send) => {
    vi.useFakeTimers()
    hang()
    const settled = vi.fn()
    const error = send().catch((e: unknown) => {
      settled()
      return e
    })

    await vi.advanceTimersByTimeAsync(REQUEST_TIMEOUT_MS - 1)
    expect(settled).not.toHaveBeenCalled()
    await vi.advanceTimersByTimeAsync(1)

    await expect(error).resolves.toMatchObject({
      kind: 'timeout',
      message: 'The request took too long',
    })
  })

  it('stops when the caller cancels', async () => {
    hang()
    const controller = new AbortController()
    const request = askQuestion('Why?', { signal: controller.signal })

    controller.abort()

    await expect(request).rejects.toMatchObject({ kind: 'cancelled' })
  })

  it('does not wait if the signal is already aborted', async () => {
    hang()
    const controller = new AbortController()
    controller.abort()

    await expect(
      uploadDocument(pdf, { signal: controller.signal }),
    ).rejects.toMatchObject({ kind: 'cancelled' })
  })

  it('clears the timer once the request finishes', async () => {
    vi.useFakeTimers()
    respond(200, { answer: 'Yes.', sources: [] })

    await askQuestion('Why?')

    expect(vi.getTimerCount()).toBe(0)
  })
})
