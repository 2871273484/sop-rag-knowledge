<script setup>
import { ref } from 'vue'
import { message } from 'ant-design-vue'
import { Icon } from '@iconify/vue'
import search from '@iconify-icons/ph/magnifying-glass'
import { examples } from '../../stores/chatEntry'
import { retrieveSop } from '../../api/retrieve'
import PageHead from '../../components/PageHead.vue'

const query = ref('')
const loading = ref(false)
const result = ref(null)

async function handleSearch() {
  if (loading.value) return
  const text = query.value.trim()
  if (!text) {
    message.warning('请输入检索问题')
    return
  }
  loading.value = true
  try {
    result.value = await retrieveSop(text)
  } finally {
    loading.value = false
  }
}

function score(value) {
  if (value == null) return '—'
  return Number(value).toFixed(4)
}
</script>

<template>
  <div>
    <PageHead
      title="混合检索"
      note="搜关键词或问题，直接看原文。"
    />

    <div class="search-bar surface">
      <a-input-search
        v-model:value="query"
        placeholder="输入机台、编号或问题"
        enter-button="检索"
        size="large"
        :loading="loading"
        @search="handleSearch"
      >
        <template #prefix><Icon :icon="search" width="21" /></template>
      </a-input-search>
      <div class="samples">
        <button v-for="text in ['SOP-WB-003', ...examples]" :key="text" :disabled="loading" @click="query = text; handleSearch()">{{ text }}</button>
      </div>
    </div>
    <details class="method">
      <summary>检索结果怎么排？</summary>
      <p>先用 BGE-M3 找候选片段。稠密检索取前 20 条，余弦相似度至少 0.5。稀疏检索也取前 20 条。RRF 合并排名（k=60）。bge-reranker-v2-m3 精排后，保留前 5 条和上下文。</p>
    </details>

    <a-spin :spinning="loading">
      <template v-if="result">
        <div class="meta-line">
          编码 {{ result.embedMs }} ms · 稠密 {{ result.denseHits.length }} · 稀疏 {{ result.sparseHits.length }} ·
          RRF {{ result.rrfHits.length }} · 精排{{ result.rerankUsed ? '已启用' : '回退' }} · 最终 {{ result.hits.length }}
        </div>

        <h3>精排 Top5</h3>
        <a-empty v-if="!result.hits.length" description="没有召回到可用片段" />
        <div v-for="(hit, index) in result.hits" :key="hit.chunkId" class="hit-card surface">
          <div class="hit-head">
            <strong><b>#{{ index + 1 }}</b> {{ hit.documentCode || '未编号' }} {{ hit.documentTitle || hit.fileName }}</strong>
            <span>精排 {{ score(hit.rerankScore) }} · RRF {{ score(hit.rrfScore) }}</span>
          </div>
          <p class="hit-sub">
            来源 {{ hit.documentCode || '未编号' }}-{{ hit.version || '未知版本' }} ·
            章节 {{ hit.sectionNo || '—' }} · 页 {{ hit.pageNo || '—' }} ·
            召回 {{ (hit.sources || []).join(' + ') || '—' }} ·
            稠密 {{ score(hit.denseScore) }} · 稀疏 {{ score(hit.sparseScore) }}
          </p>
          <p class="hit-content">{{ hit.content }}</p>
          <details v-if="hit.parentContent">
            <summary>查看上下文</summary>
            <p>{{ hit.parentContent }}</p>
          </details>
        </div>

        <a-collapse class="debug-collapse">
          <a-collapse-panel key="dense" :header="`稠密召回 ${result.denseHits.length}`">
            <p v-for="hit in result.denseHits" :key="'d-' + hit.chunkId">
              #{{ hit.denseRank }} {{ hit.documentCode }} {{ score(hit.denseScore) }} · {{ hit.content }}
            </p>
          </a-collapse-panel>
          <a-collapse-panel key="sparse" :header="`稀疏召回 ${result.sparseHits.length}`">
            <p v-for="hit in result.sparseHits" :key="'s-' + hit.chunkId">
              #{{ hit.sparseRank }} {{ hit.documentCode }} {{ score(hit.sparseScore) }} · {{ hit.content }}
            </p>
          </a-collapse-panel>
          <a-collapse-panel key="rrf" :header="`RRF 融合 ${result.rrfHits.length}`">
            <p v-for="(hit, index) in result.rrfHits" :key="'r-' + hit.chunkId">
              #{{ index + 1 }} {{ hit.documentCode }} RRF {{ score(hit.rrfScore) }} · {{ hit.content }}
            </p>
          </a-collapse-panel>
        </a-collapse>
      </template>
    </a-spin>
  </div>
</template>

<style scoped>
.search-bar {
  padding: clamp(14px, 2vw, 28px);
  margin-bottom: 16px;
}
.search-bar :deep(.ant-input-prefix) { color: var(--muted); margin-right: 10px; }
.samples { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 14px; }
.samples button { border: none; background: #eef5f2; color: #38645f; font-size: 13px; padding: 6px 10px; border-radius: 8px; }
.samples button:not(:disabled):hover { background: #dbf0e8; color: var(--teal); }
.method { margin-bottom: 24px; }
summary { color: var(--teal); }
.hit-head b { color: var(--teal); margin-right: 6px; }
.hit-head strong { font-size: 16px; }
.hit-head span { font-size: 13px; color: var(--teal); }

.meta-line {
  margin-bottom: 12px;
  color: var(--muted);
}

.hit-card {
  margin-bottom: 12px;
  padding: 20px 22px;
  overflow-wrap: anywhere;
}

.hit-head {
  display: flex;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}

.hit-sub {
  margin: 8px 0 14px;
  color: var(--muted);
  font-size: 13px;
}

.hit-content {
  margin: 0 0 12px;
  font-size: 15px;
  line-height: 1.9;
  white-space: pre-wrap;
}

details {
  margin-top: 8px;
}

details p {
  margin: 8px 0 0;
  color: rgba(0, 0, 0, 0.65);
  white-space: pre-wrap;
}

.debug-collapse {
  margin-top: 16px;
}

.debug-collapse p {
  margin: 0 0 8px;
  white-space: pre-wrap;
}
</style>
