<script setup>
import { useRoute } from 'vue-router'
import { Icon } from '@iconify/vue'
import house from '@iconify-icons/ph/house'
import chat from '@iconify-icons/ph/chat-circle-dots'
import search from '@iconify-icons/ph/magnifying-glass'
import files from '@iconify-icons/ph/files'
import filePlus from '@iconify-icons/ph/file-plus'
import sync from '@iconify-icons/ph/arrows-clockwise'
import chats from '@iconify-icons/ph/chats-circle'
import chart from '@iconify-icons/ph/chart-bar'
import users from '@iconify-icons/ph/users'
import { useUserStore } from '../stores/user'

defineProps({ compact: Boolean })
defineEmits(['navigate'])
const route = useRoute()
const user = useUserStore()
const groups = [
  { title: '工作空间', links: [
    ['/', '首页', house], ['/chat', 'SOP 问答', chat], ['/retrieve', '混合检索', search],
    ['/document', '文档列表', files],
  ] },
  { title: '知识库', admin: true, links: [
    ['/document/parse', '文档解析', filePlus],
    ['/document/update', '文档更新', sync], ['/faq', 'FAQ 管理', chats],
  ] },
  { title: '管理', admin: true, links: [
    ['/eval', '评测集', chart], ['/user', '用户管理', users],
  ] },
]

function active(path) {
  return route.path === path || (path === '/document' && route.params.id != null)
    || (path === '/user' && route.path === '/user/add')
}
</script>

<template>
  <nav :class="{ compact }" aria-label="主导航">
    <router-link to="/" class="brand" aria-label="Positive 首页" @click="$emit('navigate')">
      <img src="/positive.svg" alt="" width="36" height="36" />
      <span v-if="!compact">Positive</span>
    </router-link>
    <template v-for="group in groups" :key="group.title">
      <section v-if="!group.admin || user.isAdmin">
        <h2 v-if="!compact">{{ group.title }}</h2>
        <router-link
          v-for="[path, label, icon] in group.links" :key="path" :to="path"
          :class="['nav-item', { active: active(path) }]"
          :aria-label="label" :title="compact ? label : undefined" @click="$emit('navigate')"
        >
          <Icon :icon="icon" width="21" />
          <span v-if="!compact">{{ label }}</span>
        </router-link>
      </section>
    </template>
  </nav>
</template>

<style scoped>
nav { padding: 0 15px 24px; }
.brand { height: 84px; padding-left: 11px; }
section { margin-top: 22px; }
section:first-of-type { margin-top: 12px; }
h2 { margin: 0 14px 9px; color: var(--muted); font-size: 12px; font-weight: 500; letter-spacing: .08em; }
.nav-item {
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 0 14px;
  min-height: 44px;
  border-radius: 11px;
  margin-top: 4px;
  color: #425855;
  font-size: 15px;
  transition: background .18s ease-out, color .18s ease-out;
}
.nav-item:hover { color: var(--teal); background: #f0f6f4; }
.nav-item.active { background: linear-gradient(105deg, #d7f0e9, #e4f5f0); color: #016960; font-weight: 650; }
.nav-item.active::after { content: ''; margin-left: auto; width: 6px; height: 6px; background: #128779; border-radius: 50%; }
.compact { padding-inline: 12px; }
.compact a { justify-content: center; padding: 0; }
.compact section + section { border-top: 1px solid var(--line); padding-top: 14px; }
.compact .nav-item.active::after { display: none; }
</style>
