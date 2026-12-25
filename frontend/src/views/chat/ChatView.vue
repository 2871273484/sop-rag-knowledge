<script setup>
import { computed, nextTick, ref } from 'vue'
import { message } from 'ant-design-vue'
import { streamChat } from '../../api/chat'
import PageHead from '../../components/PageHead.vue'

const question = ref('')
const sessionId = ref('')
const loading = ref(false)
const answer = ref('')
const steps = ref([])
const citations = ref([])
const evalItems = ref([])
const citationWarning = ref('')
const route = ref('')
const refused = ref(false)
const sourceOpen = ref(false)
const sourceHit = ref(null)
const detailOpen = ref(false)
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

async function handleAsk() {
  const text = question.value.trim()
  if (!text) {
    message.warning('请输入问题')
    return
  }
  loading.value = true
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
          route.value = payload.route || ''
          refused.value = Boolean(payload.refused)
          citations.value = payload.citations || citations.value
          evalItems.value = payload.evalItems || []
          citationWarning.value = payload.citationWarning || ''
          if (!answer.value) {
            answer.value = payload.answer || ''
          }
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
    await nextTick()
    listRef.value?.scrollTo({ top: 0, behavior: 'smooth' })
  }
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
  <div>
    <PageHead
      kicker="问答"
      title="SOP 问答"
      note="先看答案。需要核对时点引用编号或下方溯源；检索过程放在详情里。"
    />

    <div class="ask-bar">
      <a-textarea
        v-model:value="question"
        :rows="3"
        placeholder="例如：如何建立程式、焊接温度设多少、那个胶水怎么涂"
      />
      <a-button type="primary" :loading="loading" @click="handleAsk">提问</a-button>
    </div>

    <div ref="listRef" class="chat-panel">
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
