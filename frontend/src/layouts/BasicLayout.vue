<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { LogoutOutlined, UserOutlined } from '@ant-design/icons-vue'
import { useUserStore } from '../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const selectedKeys = computed(() => {
  if (route.path.startsWith('/user')) return ['/user']
  if (route.path.startsWith('/retrieve')) return ['/retrieve']
  if (route.path.startsWith('/chat')) return ['/chat']
  if (route.path.startsWith('/faq')) return ['/faq']
  if (route.path.startsWith('/eval')) return ['/eval']
  if (route.path.startsWith('/document/parse')) return ['/document/parse']
  if (route.path.startsWith('/document/update')) return ['/document/update']
  if (route.path.startsWith('/document')) return ['/document']
  if (route.path === '/') return ['/']
  return []
})

const displayName = computed(
  () => userStore.currentUser?.userName || userStore.currentUser?.userAccount || '用户',
)

const avatarText = computed(() => displayName.value.charAt(0) || 'U')
const isHome = computed(() => route.path === '/')

function onMenu({ key }) {
  if (key !== route.path) router.push(key)
}

async function onLogout() {
  try {
    await userStore.logout()
    message.success('已退出登录')
  } catch {
    userStore.currentUser = null
  }
  router.push('/login')
}
</script>

<template>
  <a-layout class="shell">
    <div class="top-nav">
      <div class="nav-left">
        <span class="logo" @click="router.push('/')">Positive</span>
        <a-menu mode="horizontal" :selected-keys="selectedKeys" @click="onMenu">
          <a-menu-item key="/">首页</a-menu-item>
          <a-menu-item key="/chat">SOP 问答</a-menu-item>
          <a-menu-item v-if="userStore.isAdmin" key="/faq">FAQ 管理</a-menu-item>
          <a-menu-item v-if="userStore.isAdmin" key="/eval">评测集</a-menu-item>
          <a-menu-item key="/retrieve">混合检索</a-menu-item>
          <a-menu-item v-if="userStore.isAdmin" key="/document">文档</a-menu-item>
          <a-menu-item v-if="userStore.isAdmin" key="/document/parse">文档解析</a-menu-item>
          <a-menu-item v-if="userStore.isAdmin" key="/document/update">文档更新</a-menu-item>
          <a-menu-item v-if="userStore.isAdmin" key="/user">用户管理</a-menu-item>
        </a-menu>
      </div>
      <div class="nav-right">
        <a-dropdown>
          <div class="user-info">
            <a-avatar :src="userStore.currentUser?.userAvatar" size="small">
              {{ avatarText }}
            </a-avatar>
            <span>{{ displayName }}</span>
          </div>
          <template #overlay>
            <a-menu>
              <a-menu-item @click="router.push('/profile')">
                <UserOutlined /> 个人信息
              </a-menu-item>
              <a-menu-item @click="onLogout">
                <LogoutOutlined /> 退出登录
              </a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
      </div>
    </div>
    <a-layout-content :class="['content', { 'content-home': isHome }]">
      <router-view />
    </a-layout-content>
  </a-layout>
</template>

<style scoped>
.top-nav {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 60px;
  padding: 0 24px;
  background: #fff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.nav-left {
  display: flex;
  align-items: center;
  gap: 20px;
  min-width: 0;
}

.logo {
  flex: none;
  color: #1677ff;
  font-size: 18px;
  font-weight: 600;
  cursor: pointer;
}

.nav-left :deep(.ant-menu-horizontal) {
  border-bottom: none;
  line-height: 58px;
  background: transparent;
}

.nav-right .user-info {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 12px;
  border-radius: 20px;
  cursor: pointer;
}

.nav-right .user-info:hover {
  background: #f5f5f5;
}

.content {
  margin: 16px;
  padding: 16px 24px 32px;
  background: #fff;
  border-radius: 8px;
}

.content-home {
  margin: 0;
  padding: 0;
  background: #0b1020;
  border-radius: 0;
}

@media (max-width: 720px) {
  .top-nav {
    padding: 0 12px;
  }

  .nav-left {
    gap: 8px;
  }

  .nav-right .user-info span {
    display: none;
  }
}
</style>
