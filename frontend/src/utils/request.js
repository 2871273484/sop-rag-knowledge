import axios from 'axios'
import { message } from 'ant-design-vue'

function readableError(text) {
  if (!text) return '操作失败'
  if (text.length > 80 || text.includes('SQL') || text.includes('Exception') || text.includes('###')) {
    return '服务出错了，请稍后再试'
  }
  return text
}

const request = axios.create({
  baseURL: '/api',
  timeout: 15000,
  withCredentials: true,
})

request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (!body || typeof body.code !== 'number') {
      return body
    }
    if (body.code === 0) {
      return body.data
    }
    const error = new Error(readableError(body.message))
    error.code = body.code
    if (!response.config.silent) {
      if (body.code === 40100) {
        message.warning(readableError(body.message) === '操作失败' ? '请先登录' : readableError(body.message))
        Promise.all([import('../router'), import('../stores/user')]).then(
          ([{ default: router }, { useUserStore }]) => {
            const store = useUserStore()
            store.currentUser = null
            const path = router.currentRoute.value.path
            if (path !== '/login' && path !== '/register') {
              router.push({ path: '/login', query: { redirect: path } })
            }
          },
        )
      } else {
        message.error(error.message)
      }
    }
    return Promise.reject(error)
  },
  (error) => {
    if (!error.config?.silent) {
      message.error('无法连接服务器')
    }
    return Promise.reject(error)
  },
)

export default request
