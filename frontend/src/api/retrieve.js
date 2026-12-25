import request from '../utils/request'

export function retrieveSop(query) {
  return request.post('/retrieve', { query }, { timeout: 120000 })
}
