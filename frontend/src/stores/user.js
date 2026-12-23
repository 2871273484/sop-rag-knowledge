import { defineStore } from 'pinia'
import { getLoginUser, login as loginApi, logout as logoutApi } from '../api/user'
import { isAdminRole } from '../utils/format'

let loadingPromise = null

function stripSecret(user) {
  if (!user) return null
  const next = { ...user }
  delete next.userPassword
  return next
}

export const useUserStore = defineStore('user', {
  state: () => ({
    currentUser: null,
    loaded: false,
  }),
  getters: {
    isLogin: (state) => !!state.currentUser?.id,
    isAdmin: (state) => isAdminRole(state.currentUser?.userRole),
  },
  actions: {
    setUser(user) {
      this.currentUser = stripSecret(user)
    },
    async fetchCurrent(force = false) {
      if (this.loaded && !force) return
      if (loadingPromise && !force) return loadingPromise
      const task = (async () => {
        try {
          this.setUser(await getLoginUser())
        } catch {
          this.currentUser = null
        } finally {
          this.loaded = true
        }
      })()
      loadingPromise = task
      try {
        await task
      } finally {
        if (loadingPromise === task) loadingPromise = null
      }
    },
    async login(payload) {
      this.setUser(await loginApi(payload))
      this.loaded = true
    },
    async logout() {
      await logoutApi()
      this.currentUser = null
    },
  },
})
