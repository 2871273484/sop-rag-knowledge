import request from '../utils/request'

export async function streamChat({ question, sessionId }, handlers = {}) {
  const response = await fetch('/api/chat/stream', {
    method: 'POST',
    credentials: 'include',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ question, sessionId }),
  })
  if (!response.ok) {
    throw new Error('问答请求失败')
  }
  const contentType = response.headers.get('content-type') || ''
  if (contentType.includes('application/json')) {
    const body = await response.json()
    throw new Error(body?.message || '问答失败')
  }
  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  while (true) {
    const { value, done } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const parts = buffer.split('\n\n')
    buffer = parts.pop() || ''
    for (const part of parts) {
      dispatchSse(part, handlers)
    }
  }
  if (buffer.trim()) {
    dispatchSse(buffer, handlers)
  }
}

export function listChatSessions(limit = 20) {
  return request.get('/chat/sessions', { params: { limit } })
}

export function loadChatHistory(sessionId) {
  return request.get('/chat/history', { params: { sessionId } })
}

function dispatchSse(block, handlers) {
  const lines = block.split('\n')
  let event = 'message'
  const dataLines = []
  for (const line of lines) {
    if (line.startsWith('event:')) {
      event = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trim())
    }
  }
  if (!dataLines.length) return
  const raw = dataLines.join('\n')
  let data = raw
  try {
    data = JSON.parse(raw)
  } catch {
    data = raw
  }
  if (event === 'step') handlers.onStep?.(data)
  else if (event === 'token') handlers.onToken?.(typeof data === 'string' ? data : String(data))
  else if (event === 'cite') handlers.onCite?.(data)
  else if (event === 'done') handlers.onDone?.(data)
  else if (event === 'error' || event === 'business-error') {
    handlers.onError?.(typeof data === 'string' ? data : data?.message || '问答失败')
  }
}
