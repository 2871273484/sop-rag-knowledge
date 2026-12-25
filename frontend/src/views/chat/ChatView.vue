<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { listChatSessions, loadChatHistory, streamChat } from '../../api/chat'
import PageHead from '../../components/PageHead.vue'
import { formatTime } from '../../utils/format'

const SESSION_KEY = 'sop-rag-chat-session'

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
const sourceOpen = ref(false)
const sourceHit = ref(null)
const detailOpen = ref(false)
const historyOpen = ref(false)
const sessions = ref([])
const listRef = ref()

const currentStep = computed(() => steps.value[steps.value.length - 1] || null)
const citedList = computed(() => citations.value.filter((item) => item.cited || item.verified))
const sourceActions = computed(() => {
  if (citedList.value.length) return citedList.value
  if (refused.value) return citations.value
  return []
})
const hasDetails = computed(() => steps.value.length || evalItems.value.length || citations.value.length)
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
  const text = question.value.trim()
  if (!text) {
    message.warning('请输入问题')
    return
  }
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
          if (!answer.value) {
            answer.value = payload.answer || ''
          }
          turns.value = [
            ...turns.value,
            { role: 'user', content: text },
            { role: 'assistant', content: answer.value, route: route.value },
          ]
        },
        onError(err) {
          message.error(err || '问答失败')
        },
      },
    )
  } catch (error) {
    message.error(error.message || '问答失败')
  } finally {
    loading.value = false
    pendingQuestion.value = ''
    await nextTick()
    listRef.value?.scrollTo({ top: listRef.value.scrollHeight, behavior: 'smooth' })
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
}

function startNewChat() {
  sessionId.value = ''
  persistSession()
  turns.value = []
  resetLiveAnswer()
  question.value = ''
}

async function restoreSession(id) {
  if (!id) return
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
    }))
    const lastAssistant = [...messages].reverse().find((item) => item.role === 'assistant')
    if (lastAssistant) {
      answer.value = lastAssistant.content || ''
      route.value = lastAssistant.route || ''
      refused.value = lastAssistant.route === 'refuse'
    }
  } catch {
    sessionStorage.removeItem(SESSION_KEY)
  }
}

async function openHistory() {
  historyOpen.value = true
  try {
    sessions.value = (await listChatSessions(20)) || []
  } catch {
    sessions.value = []
  }
}

async function openSession(item) {
  historyOpen.value = false
  resetLiveAnswer()
  await restoreSession(item.sessionId)
}

onMounted(async () => {
  const saved = sessionStorage.getItem(SESSION_KEY)
  if (saved) {
    await restoreSession(saved)
  }
})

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
  <div>
    <PageHead
      kicker="问答"
      title="SOP 问答"
      note="同一会话会记住最近 10 轮。追问上一个参数或章节时，直接接着问。"
    >
      <a-space>
        <a-button @click="openHistory">历史会话</a-button>
        <a-button @click="startNewChat">新开一轮</a-button>
      </a-space>
    </PageHead>

    <div class="ask-bar">
      <a-textarea
        v-model:value="question"
        :rows="3"
        placeholder="例如：如何建立程式、焊接温度设多少、那个胶水怎么涂。Enter 发送，Shift+Enter 换行"
        @keydown="onAskKeydown"
      />
      <a-button type="primary" :loading="loading" @click="handleAsk">提问</a-button>
    </div>

    <div ref="listRef" class="chat-panel">
      <div v-for="(turn, index) in pastTurns" :key="'turn-' + index" class="turn-card" :class="turn.role">
        <div class="turn-head">{{ turn.role === 'user' ? '提问' : '回答' }}</div>
        <div class="turn-body">{{ turn.content }}</div>
      </div>

      <div v-if="pendingQuestion" class="turn-card user">
        <div class="turn-head">提问</div>
        <div class="turn-body">{{ pendingQuestion }}</div>
      </div>

      <p v-if="loading && currentStep" class="status-line">
        {{ currentStep.title }}<span v-if="!answer">，请稍等</span>
      </p>

      <div v-if="answer" class="answer-card" :class="{ refused }">
        <div class="answer-head">
          <span>回答</span>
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
      </div>
    </div>

    <a-drawer
      v-model:open="historyOpen"
      title="历史会话"
      width="420"
      destroy-on-close
    >
      <p v-if="!sessions.length" class="source-meta">还没有可查的历史会话。</p>
      <button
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
.ask-bar {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 12px;
  align-items: start;
  margin-bottom: 16px;
}

.turn-card {
  margin-top: 12px;
  padding: 12px 14px;
  border: 1px solid #f0f0f0;
  border-radius: 8px;
  background: #fafafa;
}

.turn-card.user {
  background: #f6ffed;
  border-color: #d9f7be;
}

.turn-head {
  color: rgba(0, 0, 0, 0.45);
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
  border: 1px solid #f0f0f0;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  text-align: left;
}

.history-item span {
  color: rgba(0, 0, 0, 0.45);
  font-size: 12px;
}

.chat-panel {
  max-height: calc(100vh - 280px);
  overflow: auto;
}

.status-line {
  margin: 0 0 12px;
  color: rgba(0, 0, 0, 0.45);
}

.answer-card,
.cite-card,
.eval-list {
  margin-top: 12px;
  padding: 12px 14px;
  border: 1px solid #f0f0f0;
  border-radius: 8px;
  background: #fff;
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
  color: #1677ff;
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
  border: 1px solid #d9d9d9;
  border-radius: 999px;
  background: #fafafa;
  color: rgba(0, 0, 0, 0.88);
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

.source-meta {
  color: rgba(0, 0, 0, 0.45);
}
</style>
