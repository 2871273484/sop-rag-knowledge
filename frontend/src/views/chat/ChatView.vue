<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { Icon } from '@iconify/vue'
import clock from '@iconify-icons/ph/clock-counter-clockwise'
import plus from '@iconify-icons/ph/plus'
import arrow from '@iconify-icons/ph/arrow-up'
import { chatEntry, examples } from '../../stores/chatEntry'
import { listChatSessions, loadChatHistory, streamChat } from '../../api/chat'
import PageHead from '../../components/PageHead.vue'
import { formatTime } from '../../utils/format'
import { useUserStore } from '../../stores/user'

const SESSION_KEY = 'sop-rag-chat-session'
const userStore = useUserStore()

const question = ref('')
const sessionId = ref('')
const loading = ref(false)
const answer = ref('')
const pendingQuestion = ref('')
const turns = ref([])
const steps = ref([])
const citations = ref([])
const evalItems = ref([])
const citationWarning = ref('')
const route = ref('')
const refused = ref(false)
const traceId = ref('')
const traceUrl = ref('')
const sourceOpen = ref(false)
const sourceHit = ref(null)
const detailOpen = ref(false)
const historyOpen = ref(false)
const sessions = ref([])
const listRef = ref()
const restoring = ref(false)
const historyLoading = ref(false)
const inputRef = ref()
let follow = true

function trackScroll() {
  const el = listRef.value
  follow = el.scrollHeight - el.scrollTop - el.clientHeight < 70
}

watch([answer, pendingQuestion, turns, steps], () => {
  if (follow && listRef.value) listRef.value.scrollTop = listRef.value.scrollHeight
}, { flush: 'post' })

const currentStep = computed(() => steps.value[steps.value.length - 1] || null)
const citedList = computed(() => citations.value.filter((item) => item.cited || item.verified))
const sourceActions = computed(() => {
  if (citedList.value.length) return citedList.value
  if (refused.value) return citations.value
  return []
})
const hasDetails = computed(() => steps.value.length || evalItems.value.length || citations.value.length)
const showTrace = computed(() => userStore.isAdmin && Boolean(traceUrl.value))
const answerParts = computed(() => splitAnswer(answer.value))
const pastTurns = computed(() => {
  if (!answer.value || !turns.value.length) {
    return turns.value
  }
  const last = turns.value[turns.value.length - 1]
  if (last?.role === 'assistant' && last.content === answer.value) {
    return turns.value.slice(0, -1)
  }
  return turns.value
})

function onAskKeydown(event) {
  if (event.key !== 'Enter' || event.shiftKey || event.isComposing || event.keyCode === 229) {
    return
  }
  event.preventDefault()
  if (!loading.value) {
    handleAsk()
  }
}

async function handleAsk() {
  if (loading.value || restoring.value) return
  const text = question.value.trim()
  if (!text) {
    message.warning('请输入问题')
    return
  }
  follow = true
  loading.value = true
  pendingQuestion.value = text
  question.value = ''
  answer.value = ''
  steps.value = []
  citations.value = []
  evalItems.value = []
  citationWarning.value = ''
  route.value = ''
  refused.value = false
  traceId.value = ''
  traceUrl.value = ''
  detailOpen.value = false
  try {
    await streamChat(
      { question: text, sessionId: sessionId.value },
      {
        onStep(step) {
          steps.value = [...steps.value, step]
        },
        onToken(token) {
          answer.value += token
        },
        onCite(payload) {
          citations.value = Array.isArray(payload) ? payload : []
        },
        onDone(payload) {
          sessionId.value = payload.sessionId || sessionId.value
          persistSession()
          route.value = payload.route || ''
          refused.value = Boolean(payload.refused)
          citations.value = payload.citations || citations.value
          evalItems.value = payload.evalItems || []
          citationWarning.value = payload.citationWarning || ''
          traceId.value = payload.traceId || ''
          traceUrl.value = payload.traceUrl || ''
          if (!answer.value) {
            answer.value = payload.answer || ''
          }
          turns.value = [
            ...turns.value,
            { role: 'user', content: text },
            { role: 'assistant', content: answer.value, route: route.value, traceId: traceId.value, traceUrl: traceUrl.value },
          ]
        },
        onError(err) {
          message.error(err || '问答失败')
          if (!answer.value) {
            question.value = text
          }
        },
      },
    )
  } catch (error) {
    message.error(error.message || '问答失败')
    if (!answer.value) {
      question.value = text
    }
  } finally {
    loading.value = false
    pendingQuestion.value = ''
  }
}

function persistSession() {
  if (sessionId.value) {
    sessionStorage.setItem(SESSION_KEY, sessionId.value)
  } else {
    sessionStorage.removeItem(SESSION_KEY)
  }
}

function resetLiveAnswer() {
  answer.value = ''
  pendingQuestion.value = ''
  steps.value = []
  citations.value = []
  evalItems.value = []
  citationWarning.value = ''
  route.value = ''
  refused.value = false
  traceId.value = ''
  traceUrl.value = ''
}

function startNewChat() {
  sessionId.value = ''
  persistSession()
  turns.value = []
  resetLiveAnswer()
  question.value = ''
  inputRef.value?.focus()
}

async function restoreSession(id) {
  if (!id) return
  restoring.value = true
  follow = true
  try {
    const history = await loadChatHistory(id)
    const messages = history?.messages || []
    if (!messages.length) {
      sessionStorage.removeItem(SESSION_KEY)
      return
    }
    sessionId.value = history.sessionId || id
    persistSession()
    turns.value = messages.map((item) => ({
      role: item.role,
      content: item.content,
      route: item.route,
      traceId: item.traceId,
      traceUrl: item.traceUrl,
    }))
    const lastAssistant = [...messages].reverse().find((item) => item.role === 'assistant')
    if (lastAssistant) {
      answer.value = lastAssistant.content || ''
      route.value = lastAssistant.route || ''
      refused.value = lastAssistant.route === 'refuse'
      traceId.value = lastAssistant.traceId || ''
      traceUrl.value = lastAssistant.traceUrl || ''
    }
  } catch {
    sessionStorage.removeItem(SESSION_KEY)
  } finally {
    restoring.value = false
  }
}

async function openHistory() {
  historyOpen.value = true
  historyLoading.value = true
  try {
    sessions.value = (await listChatSessions(20)) || []
  } catch {
    sessions.value = []
  } finally {
    historyLoading.value = false
  }
}

async function openSession(item) {
  historyOpen.value = false
  resetLiveAnswer()
  await restoreSession(item.sessionId)
}

onMounted(async () => {
  const entry = chatEntry.value
  chatEntry.value = null
  if (entry?.question || entry?.fresh) {
    startNewChat()
    if (entry.question) {
      question.value = entry.question
      await handleAsk()
    }
    return
  }
  await restoreSession(entry?.sessionId || sessionStorage.getItem(SESSION_KEY))
  if (entry?.history) openHistory()
})

function pickExample(text) {
  question.value = text
  nextTick(() => inputRef.value?.focus())
}

function splitAnswer(text) {
  if (!text) return []
  const parts = []
  const pattern = /\[(\d+)\]/g
  let last = 0
  let match = pattern.exec(text)
  while (match) {
    if (match.index > last) {
      parts.push({ type: 'text', value: text.slice(last, match.index) })
    }
    parts.push({ type: 'cite', value: match[0], index: Number(match[1]) })
    last = match.index + match[0].length
    match = pattern.exec(text)
  }
  if (last < text.length) {
    parts.push({ type: 'text', value: text.slice(last) })
  }
  return parts
}

function findCitation(index) {
  return citations.value.find((item) => item.index === index) || null
}

function openCitation(index) {
  const hit = findCitation(index)
  if (!hit) {
    message.warning('这条引用不在本次召回结果里')
    return
  }
  openSource(hit)
}

function openSource(hit) {
  sourceHit.value = hit
  sourceOpen.value = true
}

function sourceTitle(hit) {
  if (!hit) return 'SOP 原文'
  return `${hit.documentCode || '未编号'} ${hit.sectionNo || ''}`.trim()
}

function sourceLabel(hit) {
  const section = hit.sectionNo ? ` §${hit.sectionNo}` : ''
  const version = hit.version ? ` ${hit.version}` : ''
  return `[${hit.index}] ${hit.documentCode || '未编号'}${version}${section}`
}
</script>

<template>
  <div class="chat">
    <PageHead
      title="SOP 问答"
      note="同一会话记住最近 10 轮。"
    >
      <a-space>
        <a-button :disabled="loading || restoring" @click="openHistory"><Icon :icon="clock" />历史会话</a-button>
        <a-button :disabled="loading || restoring" @click="startNewChat"><Icon :icon="plus" />新建会话</a-button>
      </a-space>
    </PageHead>

    <div ref="listRef" class="chat-panel" @scroll="trackScroll">
      <a-skeleton v-if="restoring" active />
      <section v-else-if="!turns.length && !pendingQuestion && !answer" class="welcome">
        <img src="/positive.svg" width="48" alt="" />
        <h3>从一个工艺问题开始</h3>
        <button v-for="text in examples" :key="text" @click="pickExample(text)">{{ text }}</button>
      </section>
      <div v-for="(turn, index) in pastTurns" :key="'turn-' + index" class="turn-card" :class="turn.role">
        <div v-if="turn.role !== 'user'" class="turn-head"><img src="/positive.svg" width="23" alt="" /> Positive</div>
        <div class="turn-body">{{ turn.content }}</div>
        <div v-if="userStore.isAdmin && turn.role !== 'user' && turn.traceUrl" class="trace-bar">
          <a :href="turn.traceUrl" target="_blank" rel="noreferrer">查看 Trace</a>
        </div>
      </div>

      <div v-if="pendingQuestion" class="turn-card user">
        <div class="turn-body">{{ pendingQuestion }}</div>
      </div>

      <p v-if="loading && !answer" class="status-line" role="status">
        <a-spin size="small" /> {{ currentStep?.title || '正在查找 SOP' }}
      </p>

      <div v-if="answer" class="answer-card" :class="{ refused }">
        <div class="answer-head">
          <img src="/positive.svg" width="23" alt="" /><strong>Positive</strong>
          <a-tag v-if="route === 'faq'" color="green">FAQ 直出</a-tag>
          <a-tag v-else-if="route === 'rag'" color="blue">RAG 生成</a-tag>
          <a-tag v-else-if="route === 'refuse'" color="orange">拒答</a-tag>
        </div>
        <div class="answer-body">
          <template v-for="(part, index) in answerParts" :key="index">
            <button
              v-if="part.type === 'cite'"
              type="button"
              class="cite-mark"
              @click="openCitation(part.index)"
            >
              {{ part.value }}
            </button>
            <span v-else>{{ part.value }}</span>
          </template>
        </div>
        <p v-if="citationWarning" class="warn">{{ citationWarning }}</p>

        <div v-if="sourceActions.length" class="source-bar">
          <span class="source-label">溯源</span>
          <button
            v-for="hit in sourceActions"
            :key="'src-' + hit.chunkId"
            type="button"
            class="source-chip"
            @click="openSource(hit)"
          >
            {{ sourceLabel(hit) }}
            <em v-if="hit.verified">已核对</em>
            <em v-else-if="!hit.numberMatched" class="risk">数值待核</em>
          </button>
        </div>

        <div v-if="hasDetails" class="detail-bar">
          <a-button type="link" @click="detailOpen = true">查看检索详情</a-button>
        </div>
        <div v-if="showTrace" class="trace-bar">
          <a :href="traceUrl" target="_blank" rel="noreferrer">查看 Trace</a>
          <span>看这次问答的节点耗时</span>
        </div>
      </div>
    </div>

    <div class="ask-bar surface">
      <textarea
        ref="inputRef" v-model="question" rows="2" aria-label="提问"
        :placeholder="turns.length ? '继续追问，或聊聊另一个参数…' : '输入问题，尽量带上机台或工序…'"
        @keydown="onAskKeydown"
      />
      <footer>
        <span>Enter 发送 · Shift + Enter 换行</span>
        <a-button type="primary" :loading="loading" :disabled="restoring || !question.trim()" @click="handleAsk">
          <Icon v-if="!loading" :icon="arrow" />{{ loading ? '回答中' : '发送' }}
        </a-button>
      </footer>
    </div>
    <a-drawer
      v-model:open="historyOpen"
      title="历史会话"
      width="420"
      destroy-on-close
    >
      <a-skeleton v-if="historyLoading" active />
      <p v-else-if="!sessions.length" class="source-meta">还没有历史会话。</p>
      <button
        v-else
        v-for="item in sessions"
        :key="item.sessionId"
        type="button"
        class="history-item"
        @click="openSession(item)"
      >
        <strong>{{ item.title || '未命名会话' }}</strong>
        <span>{{ formatTime(item.updateTime) }}</span>
      </button>
    </a-drawer>

    <a-drawer
      v-model:open="detailOpen"
      title="检索详情"
      width="560"
      destroy-on-close
    >
      <a-timeline v-if="steps.length">
        <a-timeline-item v-for="(step, index) in steps" :key="index">
          <strong>{{ step.title }}</strong>
          <p>{{ step.detail }}</p>
        </a-timeline-item>
      </a-timeline>

      <div v-if="evalItems.length" class="eval-list">
        <h3>片段判定</h3>
        <div v-for="item in evalItems" :key="item.index" class="eval-item">
          <a-tag :color="item.relevant ? 'green' : 'default'">
            [{{ item.index }}] {{ item.relevant ? '相关' : '不相关' }}
          </a-tag>
          <span>{{ item.reason }}</span>
        </div>
      </div>

      <div v-if="citations.length" class="cite-list">
        <h3>{{ refused ? '已获取摘要' : '本轮召回片段' }}</h3>
        <div v-for="hit in citations" :key="'hit-' + hit.chunkId" class="cite-card">
          <div class="cite-head">
            <strong>{{ sourceLabel(hit) }} {{ hit.documentTitle || hit.fileName }}</strong>
          </div>
          <p>{{ hit.content }}</p>
          <a-button type="link" @click="openSource(hit)">核对原文</a-button>
        </div>
      </div>
    </a-drawer>

    <a-drawer
      v-model:open="sourceOpen"
      :title="sourceTitle(sourceHit)"
      width="520"
      destroy-on-close
    >
      <template v-if="sourceHit">
        <p class="source-meta">
          来源 {{ sourceHit.documentCode || '未编号' }}-{{ sourceHit.version || '未知版本' }} ·
          {{ sourceHit.documentTitle || sourceHit.fileName }} ·
          页 {{ sourceHit.pageNo || '—' }}
        </p>
        <h4>命中子块</h4>
        <pre>{{ sourceHit.content }}</pre>
        <h4 v-if="sourceHit.parentContent">父块上下文</h4>
        <pre v-if="sourceHit.parentContent">{{ sourceHit.parentContent }}</pre>
        <p v-if="sourceHit.warning" class="warn">{{ sourceHit.warning }}</p>
      </template>
    </a-drawer>
  </div>
</template>

<style scoped>
.chat {
  display: flex;
  flex-direction: column;
  height: calc(100dvh - var(--bar) - var(--gutter) - 42px);
  min-height: 410px;
}
.chat-panel, .ask-bar { max-width: 900px; width: 100%; margin: 0 auto; }
.chat-panel { flex: 1; overflow: auto; padding: 0 10px 16px 0; scrollbar-width: thin; }
.ask-bar { padding: 16px; box-shadow: 0 6px 28px #193d350d; }
.ask-bar:focus-within { border-color: #68b0a3; box-shadow: 0 0 0 3px #4bae991a; }
textarea {
  border: 0;
  width: 100%;
  resize: none;
  outline: 0;
  background: none;
  font-size: 16px;
}
footer { display: flex; align-items: center; justify-content: space-between; margin-top: 8px; }
footer span { font-size: 12px; color: var(--muted); }
.welcome { margin: clamp(20px, 12vh, 150px) 0 0 4%; }
.welcome h3 { font-size: clamp(22px, 2vw, 30px); margin: 12px 0 18px; }
.welcome button {
  padding: 10px 13px;
  border-radius: 12px;
  margin: 0 9px 10px 0;
  background: var(--paper);
  border: 1px solid var(--line);
}
.welcome button:hover, .history-item:hover, .source-chip:hover { border-color: #61b0a3; color: var(--teal); }
.turn-card, .answer-card { font-size: 16px; line-height: 1.85; overflow-wrap: anywhere; }

.turn-card {
  margin: 12px 0 24px;
  padding: 12px 18px;
}

.turn-card.user {
  width: fit-content;
  max-width: 86%;
  margin-left: auto;
  background: linear-gradient(130deg,#def2eb,#cfede6);
  color: #164d47;
  border-radius: 18px 18px 4px 18px;
}

.turn-head, .answer-head {
  display: flex;
  align-items: center;
  gap: 7px;
  color: var(--teal);
  font-size: 15px;
  font-weight: 650;
  margin-bottom: 6px;
}

.turn-body {
  white-space: pre-wrap;
}

.history-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  width: 100%;
  margin-bottom: 10px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--paper);
  cursor: pointer;
  text-align: left;
}

.history-item span {
  color: var(--muted);
  font-size: 12px;
}

.status-line {
  margin: 0 0 12px;
  color: var(--muted);
}

.turn-card.assistant,
.answer-card,
.cite-card,
.eval-list {
  margin-top: 12px;
  padding: 18px 22px;
  border: 1px solid var(--line);
  border-radius: 4px 18px 18px;
  background: var(--paper);
}

.answer-card.refused {
  border-color: #ffd591;
  background: #fff7e6;
}

.answer-head,
.cite-head,
.source-bar,
.detail-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.answer-head {
  margin-bottom: 8px;
}

.answer-body,
.cite-card p,
.eval-list p,
.source-meta,
h4 + pre {
  margin: 6px 0 0;
  white-space: pre-wrap;
  font-family: inherit;
}

.cite-mark,
.source-chip {
  border: 0;
  background: none;
  padding: 0;
  color: var(--teal);
  cursor: pointer;
  font: inherit;
}

.source-bar {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid #f0f0f0;
}

.source-label {
  color: rgba(0, 0, 0, 0.45);
}

.source-chip {
  padding: 2px 8px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: #f6faf8;
  color: var(--ink);
  font-size: 13px;
}

.source-chip em {
  margin-left: 6px;
  font-style: normal;
  color: #389e0d;
  font-size: 12px;
}

.source-chip em.risk {
  color: #d46b08;
}

.detail-bar {
  margin-top: 4px;
}

.trace-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 8px;
  padding-top: 10px;
  border-top: 1px dashed var(--line);
  font-size: 13px;
}

.trace-bar a {
  color: var(--teal);
  font-weight: 650;
}

.trace-bar span {
  color: var(--muted);
}

.detail-bar :deep(.ant-btn-link) {
  padding-left: 0;
}

.eval-item {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  margin-top: 8px;
}

.warn {
  color: #d46b08;
}

.source-meta, .source-label { color: var(--muted); }
@media (max-width: 640px) {
  .chat { height: calc(100dvh - var(--bar) - 32px); }
  .chat-panel { padding-right: 0; }
  .chat :deep(.note), footer span { display: none; }
  footer { justify-content: flex-end; margin-top: 0; }
  .welcome { margin: 14px 0; }
  .welcome button { display: block; }
  .ask-bar, .turn-card.assistant, .answer-card { padding: 12px; }
}
</style>
