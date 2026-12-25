<script setup>
import { ref } from 'vue'
import { message } from 'ant-design-vue'
import { retrieveSop } from '../../api/retrieve'
import PageHead from '../../components/PageHead.vue'

const query = ref('焊接温度设多少')
const loading = ref(false)
const result = ref(null)

async function handleSearch() {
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
      kicker="检索"
      title="混合检索"
      note="BGE-M3 稠密 Top20（余弦 ≥ 0.5）+ 稀疏 Top20，RRF k=60，再用 bge-reranker-v2-m3 精排取 Top5，并带回父块上下文。"
    />

    <div class="search-bar">
      <a-input-search
        v-model:value="query"
        placeholder="例如：焊接温度设多少、SOP-WB-003、那个胶水怎么涂"
        enter-button="检索"
        size="large"
        :loading="loading"
        @search="handleSearch"
      />
    </div>

    <a-spin :spinning="loading">
      <template v-if="result">
        <div class="meta-line">
          编码 {{ result.embedMs }} ms · 稠密 {{ result.denseHits.length }} · 稀疏 {{ result.sparseHits.length }} ·
          RRF {{ result.rrfHits.length }} · 精排{{ result.rerankUsed ? '已启用' : '回退' }} · 最终 {{ result.hits.length }}
        </div>

        <h3>精排 Top5</h3>
        <a-empty v-if="!result.hits.length" description="没有召回到可用片段" />
        <div v-for="(hit, index) in result.hits" :key="hit.chunkId" class="hit-card">
          <div class="hit-head">
            <strong>#{{ index + 1 }} {{ hit.documentCode || '未编号' }} {{ hit.documentTitle || hit.fileName }}</strong>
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
            <summary>父块上下文</summary>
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
  margin-bottom: 16px;
}

.meta-line {
  margin-bottom: 12px;
  color: rgba(0, 0, 0, 0.45);
}

.hit-card {
  margin-bottom: 12px;
  padding: 12px 14px;
  border: 1px solid #f0f0f0;
  border-radius: 8px;
}

.hit-head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}

.hit-sub {
  margin: 6px 0;
  color: rgba(0, 0, 0, 0.45);
}

.hit-content {
  margin: 0;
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
