<script setup>
import { nextTick, ref } from 'vue'
import { message } from 'ant-design-vue'
import { streamChat } from '../../api/chat'
import PageHead from '../../components/PageHead.vue'

const question = ref('')
const sessionId = ref('')
const loading = ref(false)
const answer = ref('')
const steps = ref([])
const citations = ref([])
const route = ref('')
const listRef = ref()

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
  route.value = ''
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
        onDone(payload) {
          sessionId.value = payload.sessionId || sessionId.value
          route.value = payload.route || ''
          citations.value = payload.citations || []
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
    listRef.value?.scrollTo({ top: listRef.value.scrollHeight, behavior: 'smooth' })
  }
}
</script>

<template>
  <div>
    <PageHead
      kicker="问答"
      title="SOP 问答"
      note="先走 FAQ 前置，相似度 ≥ 0.95 直接返回标准答案。未命中再检索、评估，不够就改写，最多两轮。"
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
      <a-timeline v-if="steps.length">
        <a-timeline-item v-for="(step, index) in steps" :key="index">
          <strong>{{ step.title }}</strong>
          <p>{{ step.detail }}</p>
        </a-timeline-item>
      </a-timeline>

      <div v-if="answer" class="answer-card">
        <div class="answer-head">
          <span>回答</span>
          <a-tag v-if="route === 'faq'" color="green">FAQ 直出</a-tag>
          <a-tag v-else-if="route === 'rag'" color="blue">RAG 生成</a-tag>
          <a-tag v-else-if="route === 'refuse'" color="orange">拒答</a-tag>
        </div>
        <pre>{{ answer }}</pre>
      </div>

      <div v-if="citations.length" class="cite-list">
        <h3>引用片段</h3>
        <div v-for="(hit, index) in citations" :key="hit.chunkId" class="cite-card">
          <strong>#{{ index + 1 }} {{ hit.documentCode }} {{ hit.sectionNo || '' }}</strong>
          <p>{{ hit.content }}</p>
        </div>
      </div>
    </div>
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

.answer-card,
.cite-card {
  margin-top: 12px;
  padding: 12px 14px;
  border: 1px solid #f0f0f0;
  border-radius: 8px;
}

.answer-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.answer-card pre {
  margin: 0;
  white-space: pre-wrap;
  font-family: inherit;
}

.cite-card p,
.chat-panel p {
  margin: 6px 0 0;
  white-space: pre-wrap;
}
</style>
