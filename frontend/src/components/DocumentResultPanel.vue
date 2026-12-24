<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  result: { type: Object, required: true },
})

const activeTab = ref('blocks')
const keyword = ref('')
const narrow = ref(false)
let mediaQuery

const typeLabel = {
  HEADING: '标题',
  PARAGRAPH: '段落',
  CLAUSE: '条款',
  TABLE_ROW: '表格行',
}

const typeColor = {
  HEADING: 'blue',
  PARAGRAPH: 'default',
  CLAUSE: 'green',
  TABLE_ROW: 'gold',
}

const columns = computed(() => {
  if (narrow.value) {
    return [
      { title: '类型', dataIndex: 'type', key: 'type', width: 84 },
      { title: '内容', dataIndex: 'text', key: 'text' },
    ]
  }
  return [
    { title: '类型', dataIndex: 'type', key: 'type', width: 100 },
    { title: '层级', dataIndex: 'level', key: 'level', width: 70 },
    { title: '页码', dataIndex: 'pageNo', key: 'pageNo', width: 70 },
    { title: '章节', dataIndex: 'sectionNo', key: 'sectionNo', width: 90 },
    { title: '内容', dataIndex: 'text', key: 'text' },
  ]
})

function blockMeta(record) {
  const parts = []
  if (record.pageNo != null) parts.push(`第 ${record.pageNo} 页`)
  if (record.sectionNo) parts.push(record.sectionNo)
  if (record.level != null) parts.push(`L${record.level}`)
  return parts.join(' · ')
}

function syncNarrow() {
  narrow.value = mediaQuery?.matches ?? false
}

onMounted(() => {
  mediaQuery = window.matchMedia('(max-width: 900px)')
  syncNarrow()
  mediaQuery.addEventListener('change', syncNarrow)
})

onBeforeUnmount(() => {
  mediaQuery?.removeEventListener('change', syncNarrow)
})

watch(
  () => props.result?.id,
  () => {
    activeTab.value = 'blocks'
    keyword.value = ''
  },
)

const filteredBlocks = computed(() => {
  const blocks = props.result?.blocks || []
  const query = keyword.value.trim()
  if (!query) return blocks
  return blocks.filter((block) => (block.text || '').includes(query))
})

const tableRows = computed(() =>
  filteredBlocks.value.map((block, index) => ({
    ...block,
    rowKey: `${index}-${block.type}-${block.sectionNo || ''}`,
  })),
)

const metaItems = computed(() => {
  const metadata = props.result?.metadata || {}
  return [
    { label: '文件编号', value: metadata.documentCode || '-' },
    { label: '文件名称', value: metadata.title || '-' },
    { label: '版本', value: metadata.version || '-' },
    { label: '文件类型', value: (props.result?.fileType || '-').toUpperCase() },
    { label: '页数', value: props.result?.pageCount ?? '-' },
    { label: '扫描件', value: props.result?.scanned ? '是' : '否' },
    { label: 'OCR', value: props.result?.ocrUsed ? '已使用' : '未使用' },
    { label: '跳过图片', value: props.result?.skippedImageCount ?? 0 },
    { label: '向量状态', value: vectorStatusText(props.result?.vectorStatus) },
    { label: '切块数量', value: props.result?.chunkCount ?? 0 },
  ]
})

function vectorStatusText(status) {
  if (status === 'ready') return '已入库'
  if (status === 'failed') return '失败'
  if (status === 'processing') return '向量化中'
  return '待向量化'
}
</script>

<template>
  <div>
    <a-alert
      v-for="(warning, index) in result.warnings || []"
      :key="index"
      class="parse-alert"
      type="warning"
      show-icon
      :message="warning"
    />

    <a-descriptions class="parse-meta" bordered size="small" :column="{ xs: 1, sm: 2, md: 2, lg: 3 }">
      <a-descriptions-item v-for="item in metaItems" :key="item.label" :label="item.label">
        {{ item.value }}
      </a-descriptions-item>
      <a-descriptions-item label="原始文件" :span="2">
        {{ result.fileName }}
      </a-descriptions-item>
      <a-descriptions-item label="结构块数量" :span="2">
        {{ result.blocks?.length || 0 }}
      </a-descriptions-item>
    </a-descriptions>

    <div class="parse-toolbar">
      <a-tabs v-model:activeKey="activeTab">
        <a-tab-pane key="blocks" tab="结构块" />
        <a-tab-pane key="plain" tab="纯文本" />
      </a-tabs>
      <a-input
        v-if="activeTab === 'blocks'"
        v-model:value="keyword"
        allow-clear
        placeholder="筛选解析内容"
        class="parse-filter"
      />
    </div>

    <a-table
      v-if="activeTab === 'blocks'"
      row-key="rowKey"
      size="small"
      :columns="columns"
      :data-source="tableRows"
      :pagination="{ pageSize: 12, showTotal: (total) => `共 ${total} 条` }"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'type'">
          <a-tag :color="typeColor[record.type] || 'default'">
            {{ typeLabel[record.type] || record.type }}
          </a-tag>
        </template>
        <template v-else-if="column.key === 'level'">
          {{ record.level ?? '-' }}
        </template>
        <template v-else-if="column.key === 'pageNo'">
          {{ record.pageNo ?? '-' }}
        </template>
        <template v-else-if="column.key === 'sectionNo'">
          {{ record.sectionNo || '-' }}
        </template>
        <template v-else-if="column.key === 'text'">
          <div>
            <div v-if="narrow && blockMeta(record)" class="block-meta">{{ blockMeta(record) }}</div>
            <div>{{ record.text }}</div>
          </div>
        </template>
      </template>
    </a-table>

    <pre v-else class="plain-text">{{ result.plainText }}</pre>
  </div>
</template>

<style scoped>
.parse-alert {
  margin-bottom: 12px;
}

.parse-meta {
  margin: 8px 0 16px;
}

.parse-meta :deep(.ant-descriptions-item-label) {
  white-space: nowrap;
}

.parse-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.parse-toolbar :deep(.ant-tabs) {
  flex: 1;
}

.parse-filter {
  width: 240px;
}

.block-meta {
  margin-bottom: 4px;
  color: rgba(0, 0, 0, 0.45);
  font-size: 12px;
}

.plain-text {
  margin: 0;
  padding: 16px;
  max-height: 560px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  background: #fafafa;
  border: 1px solid #f0f0f0;
  border-radius: 8px;
  line-height: 1.7;
}

@media (max-width: 900px) {
  .parse-toolbar {
    flex-direction: column;
    align-items: stretch;
  }

  .parse-filter {
    width: 100%;
  }
}
</style>
