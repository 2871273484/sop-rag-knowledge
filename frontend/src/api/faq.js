import request from '../utils/request'
import { cleanParams } from '../utils/format'

export function listFaqByPage(params) {
  return request.get('/faq/list/page', { params: cleanParams(params) })
}

export function addFaq(data) {
  return request.post('/faq/add', data)
}

export function updateFaq(data) {
  return request.post('/faq/update', data)
}

export function deleteFaq(id) {
  return request.post('/faq/delete', { id })
}
