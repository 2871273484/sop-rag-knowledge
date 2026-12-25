import request from '../utils/request'
import { cleanParams } from '../utils/format'

export function listEvalByPage(params) {
  return request.get('/eval/list/page', { params: cleanParams(params) })
}

export function getEvalSummary() {
  return request.get('/eval/summary')
}

export function addEvalCase(data) {
  return request.post('/eval/add', data)
}

export function updateEvalCase(data) {
  return request.post('/eval/update', data)
}

export function deleteEvalCase(id) {
  return request.post('/eval/delete', { id })
}

export function startEvalRun() {
  return request.post('/eval/run')
}

export function getLatestEvalRun() {
  return request.get('/eval/run/latest')
}
