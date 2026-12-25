import request from '../utils/request'

export function uploadAndUpdateDocument(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/document-update/upload', formData, {
    timeout: 300000,
  })
}

export function scanDocumentInbox() {
  return request.post('/document-update/scan', {}, { timeout: 600000 })
}

export function listDocumentInbox() {
  return request.get('/document-update/inbox')
}

export function listDocumentUpdateLogs(limit = 20) {
  return request.get('/document-update/logs', { params: { limit } })
}
