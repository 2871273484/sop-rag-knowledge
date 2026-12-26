import dayjs from 'dayjs'

export function formatTime(value) {
  if (value == null || value === '') return '—'
  const parsed = dayjs(value)
  return parsed.isValid() ? parsed.format('YYYY-MM-DD HH:mm') : '—'
}

export function genderText(value) {
  if (value === 0) return '男'
  if (value === 1) return '女'
  return '未填写'
}

export function isAdminRole(value) {
  return value === 'admin' || value === 1 || value === '1'
}

export function toStoredRole(value) {
  if (isAdminRole(value)) return '1'
  if (value === 'user' || value === 0 || value === '0') return '0'
  return value
}

export function roleText(value) {
  if (isAdminRole(value)) return '管理员'
  if (value === 'user' || value === 0 || value === '0') return '普通用户'
  return '未设置'
}

export const JOB_ROLE_OPTIONS = [
  { value: 'hr', label: 'HR' },
  { value: 'process', label: '工艺工程师' },
  { value: 'equipment', label: '设备工程师' },
  { value: 'operator', label: '操作员' },
]

export function jobRoleText(value) {
  const found = JOB_ROLE_OPTIONS.find((item) => item.value === value)
  return found ? found.label : '未设置岗位'
}

export function cleanParams(params) {
  const result = {}
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '') return
    result[key] = value
  })
  return result
}
