<script setup>
import { computed, ref, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { Icon } from '@iconify/vue'
import sidebar from '@iconify-icons/ph/sidebar'
import menu from '@iconify-icons/ph/list'
import calendar from '@iconify-icons/ph/calendar-blank'
import down from '@iconify-icons/ph/caret-down'
import right from '@iconify-icons/ph/caret-right'
import signOut from '@iconify-icons/ph/sign-out'
import user from '@iconify-icons/ph/user'
import { useUserStore } from '../stores/user'
import WorkspaceNav from './WorkspaceNav.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const compact = ref(false)
const drawer = ref(false)
const today = ref(new Date())
const timer = setInterval(() => { today.value = new Date() }, 60000)
onUnmounted(() => clearInterval(timer))
const dateLabel = computed(() => today.value.toLocaleDateString('zh-CN', {
  month: 'long', day: 'numeric', weekday: 'long',
}))

const displayName = computed(
  () => userStore.currentUser?.userName || userStore.currentUser?.userAccount || '用户',
)

const avatarText = computed(() => displayName.value.charAt(0) || 'U')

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
  <div class="shell" :class="{ compact }">
    <aside><WorkspaceNav :compact="compact" /></aside>
    <a-drawer v-model:open="drawer" placement="left" width="244" :closable="false" :body-style="{ padding: 0 }">
      <WorkspaceNav @navigate="drawer = false" />
    </a-drawer>
    <div class="workspace">
      <header class="toolbar">
        <button class="toggle desktop" :aria-label="compact ? '展开导航' : '收起导航'" @click="compact = !compact">
          <Icon :icon="sidebar" width="22" />
        </button>
        <button class="toggle mobile" aria-label="打开导航" @click="drawer = true">
          <Icon :icon="menu" width="23" />
        </button>
        <router-link to="/" class="crumb">SOP 知识库</router-link>
        <Icon :icon="right" color="#93a4a0" />
        <strong>{{ route.meta.title }}</strong>
        <span class="date"><Icon :icon="calendar" width="18" />{{ dateLabel }}</span>
        <a-dropdown :trigger="['click']" placement="bottomRight">
          <button class="account" aria-label="账户菜单">
            <a-avatar :src="userStore.currentUser?.userAvatar">{{ avatarText }}</a-avatar>
            <span class="username">{{ displayName }}</span>
            <Icon :icon="down" />
          </button>
          <template #overlay>
            <a-menu>
              <a-menu-item key="profile" @click="router.push('/profile')">
                <Icon :icon="user" /> 个人信息
              </a-menu-item>
              <a-menu-item key="logout" @click="onLogout">
                <Icon :icon="signOut" /> 退出登录
              </a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
      </header>
      <main class="content"><router-view /></main>
    </div>
  </div>
</template>

<style scoped>
.shell {
  --bar: 68px;
  --gutter: clamp(22px, 2.7vw, 48px);
  display: grid;
  grid-template-columns: clamp(198px, 16vw, 246px) minmax(0, 1fr);
  min-height: 100dvh;
}
.shell.compact { grid-template-columns: 74px minmax(0, 1fr); }
aside {
  position: sticky;
  top: 0;
  height: 100dvh;
  overflow: auto;
  background: linear-gradient(175deg, #fff 30%, #f8fcfa);
  border-right: 1px solid var(--line);
}
.toolbar, .toggle, .account, .date { display: flex; align-items: center; gap: 9px; }
.toolbar {
  padding: 0 var(--gutter);
  height: var(--bar);
  background: rgb(255 255 255 / 76%);
  border-bottom: 1px solid var(--line);
}
.toggle, .account { background: transparent; border: 0; border-radius: 10px; padding: 6px; cursor: pointer; }
.toggle { color: var(--muted); margin-left: -6px; }
.toggle:hover, .account:hover { background: #e8f3ef; color: var(--teal); }
.crumb, .date { color: var(--muted); }
.crumb { border-left: 1px solid var(--line); padding-left: 18px; margin-left: 3px; }
.crumb:hover { color: var(--teal); }
.date { margin-left: auto; padding-right: 20px; border-right: 1px solid var(--line); }
.account { margin-right: -6px; }
.username { max-width: 130px; white-space: nowrap; text-overflow: ellipsis; overflow: hidden; }
.content { max-width: 1530px; margin-inline: auto; padding: var(--gutter) var(--gutter) 42px; }
.mobile { display: none; }
@media (max-width: 980px) {
  .shell, .shell.compact { display: block; --bar: 60px; }
  aside, .desktop { display: none; }
  .mobile { display: flex; }
}
@media (max-width: 640px) {
  .shell { --gutter: 15px; }
  .date, .username { display: none; }
  .account { margin-left: auto; gap: 4px; }
  .crumb { padding-left: 10px; }
  .toolbar { gap: 6px; }
}
</style>
