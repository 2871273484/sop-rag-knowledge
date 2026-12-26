<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Icon } from '@iconify/vue'
import sun from '@iconify-icons/ph/sun-duotone'
import moon from '@iconify-icons/ph/moon-stars-duotone'
import arrow from '@iconify-icons/ph/arrow-right'
import diagonal from '@iconify-icons/ph/arrow-up-right'
import chat from '@iconify-icons/ph/chat-text'
import clock from '@iconify-icons/ph/clock-counter-clockwise'
import book from '@iconify-icons/ph/book-open'
import pdf from '@iconify-icons/ph/file-pdf'
import doc from '@iconify-icons/ph/file-doc'
import { useUserStore } from '../stores/user'
import { chatEntry, examples } from '../stores/chatEntry'
import { listChatSessions } from '../api/chat'
import { listDocumentByPage } from '../api/document'
import { formatTime } from '../utils/format'

const router = useRouter()
const user = useUserStore()
const hour = new Date().getHours()
const night = hour >= 18 || hour < 5
const greeting = night ? '晚上好' : hour < 12 ? '早上好' : '下午好'
const question = ref('')
const sessions = ref([])
const documents = ref([])
const loading = ref(true)
const sessionsFailed = ref(false)
const docsFailed = ref(false)

function openChat(entry) {
  chatEntry.value = entry
  router.push('/chat')
}

async function refresh() {
  loading.value = true
  const [history, docs] = await Promise.allSettled([
    listChatSessions(5),
    listDocumentByPage({ current: 1, pageSize: 4 }),
  ])
  sessionsFailed.value = history.status === 'rejected'
  docsFailed.value = docs.status === 'rejected'
  sessions.value = history.value || []
  documents.value = docs.value?.records || []
  loading.value = false
}
onMounted(refresh)
</script>

<template>
  <div>
    <section class="coast">
      <img src="../assets/positive-seaside.webp" fetchpriority="high" alt="" />
      <div class="intro">
        <p><Icon :icon="night ? moon : sun" width="23" />{{ greeting }}，{{ user.currentUser?.userName || user.currentUser?.userAccount }}</p>
        <h1>今天想查什么？</h1>
        <form @submit.prevent="question.trim() && openChat({ question: question.trim() })">
          <Icon :icon="chat" width="24" />
          <input v-model="question" aria-label="向 SOP 知识库提问" placeholder="问工艺参数、操作步骤或机台编号" />
          <button type="submit" :disabled="!question.trim()" aria-label="发送问题"><Icon :icon="arrow" width="23" /></button>
        </form>
        <div class="examples">
          <button v-for="text in examples" :key="text" @click="openChat({ question: text })">{{ text }}</button>
        </div>
      </div>
    </section>
    <div class="recent">
      <section class="surface">
        <header>
          <h2><Icon :icon="clock" />最近会话</h2>
          <button class="all" @click="openChat({ history: true })">全部会话 <Icon :icon="arrow" /></button>
        </header>
        <a-skeleton v-if="loading" active :title="false" :paragraph="{ rows: 4 }" />
        <button v-else-if="sessionsFailed" class="empty" @click="refresh">会话加载失败，重试</button>
        <button v-else-if="!sessions.length" class="empty" @click="openChat({ fresh: true })">还没有会话，问个问题 <Icon :icon="arrow" /></button>
        <button v-for="item in sessions" v-else :key="item.sessionId" class="row" @click="openChat({ sessionId: item.sessionId })">
          <Icon :icon="chat" width="20" />
          <span class="title">{{ item.title || '未命名会话' }}</span>
          <time>{{ formatTime(item.updateTime).slice(5) }}</time>
          <Icon :icon="diagonal" />
        </button>
      </section>
      <section class="surface">
        <header>
          <h2><Icon :icon="book" />最近文档</h2>
          <router-link class="all" to="/document">文档列表 <Icon :icon="arrow" /></router-link>
        </header>
        <a-skeleton v-if="loading" active :title="false" :paragraph="{ rows: 4 }" />
        <button v-else-if="docsFailed" class="empty" @click="refresh">文档加载失败，重试</button>
        <router-link v-else-if="!documents.length && user.isAdmin" class="empty" to="/document/parse">上传第一份 SOP <Icon :icon="arrow" /></router-link>
        <router-link v-else-if="!documents.length" class="empty" to="/document">当前岗位还没有可见文档 <Icon :icon="arrow" /></router-link>
        <router-link v-for="item in documents" v-else :key="item.id" class="row file" :to="`/document/${item.id}`">
          <span class="file-icon" :class="{ pdf: item.fileType === 'pdf' }"><Icon :icon="item.fileType === 'pdf' ? pdf : doc" width="24" /></span>
          <div class="title">{{ item.title || item.fileName }}<small>{{ [item.documentCode, item.version].filter(Boolean).join(' · ') }}</small></div>
          <Icon :icon="diagonal" />
        </router-link>
      </section>
    </div>
  </div>
</template>

<style scoped>
.coast {
  isolation: isolate;
  position: relative;
  overflow: hidden;
  background: linear-gradient(125deg, #e4f4f7, #fff9ea 65%);
  border-radius: 24px;
  box-shadow: inset 0 0 0 1px #23474009;
}
.coast img {
  position: absolute;
  inset: 0 0 0 auto;
  width: 79%;
  height: 100%;
  object-fit: cover;
  object-position: 78% 54%;
  mask-image: linear-gradient(90deg, transparent, #0001 12%, #0006 31%, #000 58%);
  z-index: -1;
}
.intro { width: 62%; padding: clamp(36px, 3.6vw, 60px) 0 clamp(36px, 3.6vw, 60px) 4%; }
.intro p, form, .examples, header, h2, .all, .row { display: flex; align-items: center; }
.intro p { gap: 8px; margin: 0; color: #365855; font-size: 16px; overflow-wrap: anywhere; }
.intro p svg { color: #d47b14; }
h1 { margin: 10px 0 24px; font-weight: 750; font-size: clamp(30px, 3vw, 46px); line-height: 1.32; letter-spacing: -.04em; color: #163e3c; }
form {
  gap: 12px;
  background: #fffffff5;
  padding: 9px 9px 9px 19px;
  box-shadow: 0 5px 22px #224b5720, 0 1px 4px #224b5712;
  border-radius: 18px;
  color: var(--teal);
}
form:focus-within { outline: 2px solid #33a995; }
input { flex: 1; min-width: 0; border: none; background: none; outline: none; font-size: 16px; color: var(--ink); }
input::placeholder { color: #6c817e; }
button { border: 0; background: transparent; padding: 0; }
form button { background: var(--teal); color: white; width: 44px; height: 44px; border-radius: 13px; display: grid; place-items: center; }
form button:not(:disabled):hover { background: #005e57; }
form button:disabled { background: #538e88; }
.examples { gap: 8px; margin-top: 17px; flex-wrap: wrap; }
.examples button { padding: 6px 11px; font-size: 13px; border-radius: 10px; background: #ffffffc9; color: #375553; }
.examples button:hover { background: #fff; color: var(--teal); transform: translateY(-2px); }
.recent { display: grid; grid-template-columns: minmax(0, 1.26fr) minmax(0, 1fr); gap: 22px; margin-top: 24px; }
.recent.single { grid-template-columns: minmax(0, 1fr); }
.surface { padding: 0 clamp(16px, 1.8vw, 30px) 10px; }
header { justify-content: space-between; padding: 22px 0 14px; }
h2 { margin: 0; gap: 9px; font-size: 18px; font-weight: 650; }
h2 svg { font-size: 23px; color: var(--teal); }
.all { gap: 6px; font-size: 13px; color: var(--muted); }
.row { color: var(--ink); width: 100%; gap: 12px; height: 58px; font-size: 15px; text-align: left; }
.row + .row { border-top: 1px solid #edf1ef; }
.row > svg { color: #809692; }
.row > svg:last-child { font-size: 17px; transition: transform .2s var(--ease); }
.row:hover, .row:hover > svg, .all:hover { color: var(--teal); }
.row:hover > svg:last-child { transform: translate(2px,-2px); }
.title { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
small, time { display: block; font-size: 12px; color: var(--muted); }
.file { height: 72px; }
.file-icon { padding: 7px; color: #26718b; background: #e6f3f8; border-radius: 10px; display: flex; }
.file-icon.pdf { color: #c65a3a; background: #fff0e7; }
.empty { display: block; margin: 26px 0 42px; color: var(--teal); }
@media (max-width: 1120px) {
  .intro { width: 65%; }
  .examples { gap: 5px; }
  .examples button { padding-inline: 7px; }
}
@media (max-width: 800px) {
  .recent { grid-template-columns: minmax(0, 1fr); gap: 16px; margin-top: 16px; }
  .intro { width: 70%; }
}
@media (max-width: 650px) {
  .coast img { width: 100%; height: 220px; object-position: 81% 42%; mask-image: linear-gradient(180deg, #000 55%, transparent), linear-gradient(90deg, transparent, #000 70%); mask-composite: intersect; }
  .intro { padding: 36px 15px 20px; width: 100%; }
  .intro p { font-size: 14px; max-width: 65%; }
  h1 { margin: 12px 0 47px; font-size: clamp(23px,6.2vw,30px); }
  form { padding: 7px 7px 7px 12px; gap: 7px; }
  form > svg { display: none; }
  input { font-size: 14px; }
  .examples { margin-top: 12px; }
  .examples button { font-size: 12px; }
  .row { gap: 8px; font-size: 14px; }
  .row > svg:last-child { display: none; }
}
</style>
