import request from '../utils/request'
import { cleanParams } from '../utils/format'

export function parseDocument(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post('/document/parse', formData, {
    timeout: 300000,
  })
}

export function getDocument(id) {
  return request.get('/document/get', { params: { id } })
}

export function listDocumentByPage(params) {
  return request.get('/document/list/page', { params: cleanParams(params) })
}

export function deleteDocument(id) {
  return request.post('/document/delete', { id })
}

export function vectorizeDocument(id) {
  return request.post('/document/vectorize', { id }, { timeout: 180000 })
}

export function vectorizeAllDocuments() {
  return request.post('/document/vectorize/all', {}, { timeout: 600000 })
}

export function updateDocumentAcl(id, jobRoles) {
  return request.post('/document/acl', { id, jobRoles })
}
