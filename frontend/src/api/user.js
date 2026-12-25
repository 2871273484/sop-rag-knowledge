import request from '../utils/request'
import { cleanParams, toStoredRole } from '../utils/format'

function withStoredPassword(data) {
  const payload = { ...data }
  if (!payload.userPassword) {
    delete payload.userPassword
  }
  if (payload.userRole != null && payload.userRole !== '') {
    payload.userRole = toStoredRole(payload.userRole)
  }
  return payload
}

function withStoredRole(params) {
  const next = cleanParams(params)
  if (next.userRole != null && next.userRole !== '') {
    next.userRole = toStoredRole(next.userRole)
  }
  return next
}

export function register(data) {
  return request.post('/user/register', data)
}

export function login(data) {
  return request.post('/user/login', data)
}

export function logout() {
  return request.post('/user/logout')
}

export function getLoginUser() {
  return request.get('/user/get/login', { silent: true })
}

export function addUser(data) {
  return request.post('/user/add', withStoredPassword(data))
}

export function deleteUser(id) {
  return request.post('/user/delete', { id })
}

export function updateUser(data) {
  return request.post('/user/update', withStoredPassword(data))
}

export function getUser(id) {
  return request.get('/user/get', { params: { id } })
}

export function listUser(params) {
  return request.get('/user/list', { params: withStoredRole(params) })
}

export function listUserByPage(params) {
  return request.get('/user/list/page', { params: withStoredRole(params) })
}
