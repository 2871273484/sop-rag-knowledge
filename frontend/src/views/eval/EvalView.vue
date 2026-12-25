<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import {
  addEvalCase,
  deleteEvalCase,
  getEvalSummary,
  getLatestEvalRun,
  listEvalByPage,
  startEvalRun,
  updateEvalCase,
} from '../../api/eval'
import PageHead from '../../components/PageHead.vue'
import { formatTime } from '../../utils/format'

const loading = ref(false)
const saving = ref(false)
const running = ref(false)
const caseList = ref([])
const editorOpen = ref(false)
const editingId = ref(null)
const deleteLoading = reactive({})
const summary = ref(null)
const latestRun = ref(null)
let pollTimer = null

const searchForm = reactive({
  keyword: '',
  category: undefined,
})

const editorForm = reactive({
  code: '',
  question: '',
  category: 'process',
  source: 'constructed',
  documentCode: '',
  sectionNo: '',
  goldSnippet: '',
  mustContain: '',
})

const pagination = reactive({
  current: 1,
  pageSize: 10,
  total: 0,
  showSizeChanger: true,
  pageSizeOptions: ['10', '20', '50'],
  showTotal: (total) => `共 ${total} 条`,
})

const columns = [
  { title: '编号', dataIndex: 'code', key: 'code', width: 130 },
  { title: '问题', dataIndex: 'question', key: 'question', width: 200 },
  { title: '分类', dataIndex: 'category', key: 'category', width: 110 },
  { title: '来源', dataIndex: 'source', key: 'source', width: 110 },
  { title: '目标 SOP', dataIndex: 'documentCode', key: 'documentCode', width: 120 },
  { title: '标准片段', dataIndex: 'goldSnippet', key: 'goldSnippet' },
  { title: '操作', key: 'action', width: 140 },
]

const missItems = computed(() => (latestRun.value?.items || []).filter((item) => !item.hit))

const categoryOptions = [
  { value: 'process', label: '流程咨询' },
  { value: 'identifier', label: '精确标识' },
  { value: 'colloquial', label: '口语表述' },
]

function categoryText(value) {
  return categoryOptions.find((item) => item.value === value)?.label || value || '—'
}

function sourceText(value) {
  if (value === 'engineer') return '工程师日常'
  if (value === 'constructed') return '场景构造'
  return value || '—'
}

function pct(value) {
  if (value == null) return '—'
  return `${(Number(value) * 100).toFixed(1)}%`
}

async function fetchSummary() {
  summary.value = await getEvalSummary()
}

async function fetchCaseList() {
  loading.value = true
  try {
    const page = await listEvalByPage({
      current: pagination.current,
      pageSize: pagination.pageSize,
      keyword: searchForm.keyword,
      category: searchForm.category,
    })
    caseList.value = page?.records || []
    pagination.total = Number(page?.total || 0)
  } catch {
    caseList.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

async function fetchLatestRun() {
  latestRun.value = await getLatestEvalRun()
  running.value = latestRun.value?.status === 'running'
  if (running.value) {
    startPoll()
  } else {
    stopPoll()
  }
}

function startPoll() {
  if (pollTimer) return
  pollTimer = setInterval(async () => {
    try {
      latestRun.value = await getLatestEvalRun()
      running.value = latestRun.value?.status === 'running'
      if (!running.value) {
        stopPoll()
        if (latestRun.value?.status === 'done') {
          message.success('评测完成')
        } else if (latestRun.value?.status === 'failed') {
          message.error(latestRun.value.message || '评测失败')
        }
      }
    } catch {
      stopPoll()
      running.value = false
    }
  }, 1500)
}

function stopPoll() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function handleSearch() {
  pagination.current = 1
  fetchCaseList()
}

function handleReset() {
  searchForm.keyword = ''
  searchForm.category = undefined
  pagination.current = 1
  fetchCaseList()
}

function handleTableChange(pag) {
  pagination.current = pag.current
  pagination.pageSize = pag.pageSize
  fetchCaseList()
}

function openCreate() {
  editingId.value = null
  editorForm.code = ''
  editorForm.question = ''
  editorForm.category = 'process'
  editorForm.source = 'constructed'
  editorForm.documentCode = ''
  editorForm.sectionNo = ''
  editorForm.goldSnippet = ''
  editorForm.mustContain = ''
  editorOpen.value = true
}

function openEdit(record) {
  editingId.value = record.id
  editorForm.code = record.code || ''
  editorForm.question = record.question || ''
  editorForm.category = record.category || 'process'
  editorForm.source = record.source || 'constructed'
  editorForm.documentCode = record.documentCode || ''
  editorForm.sectionNo = record.sectionNo || ''
  editorForm.goldSnippet = record.goldSnippet || ''
  editorForm.mustContain = record.mustContain || ''
  editorOpen.value = true
}

async function handleSave() {
  if (!editorForm.question.trim() || !editorForm.documentCode.trim()
      || !editorForm.goldSnippet.trim() || !editorForm.mustContain.trim()) {
    message.warning('请填写问题、目标 SOP、标准片段和命中关键词')
    return
  }
  saving.value = true
  try {
    const payload = {
      code: editorForm.code.trim(),
      question: editorForm.question.trim(),
      category: editorForm.category,
      source: editorForm.source,
      documentCode: editorForm.documentCode.trim(),
      sectionNo: editorForm.sectionNo.trim(),
      goldSnippet: editorForm.goldSnippet.trim(),
      mustContain: editorForm.mustContain.trim(),
    }
    if (editingId.value) {
      await updateEvalCase({ id: editingId.value, ...payload })
      message.success('评测题已更新')
    } else {
      await addEvalCase(payload)
      message.success('评测题已录入')
    }
    editorOpen.value = false
    await Promise.all([fetchCaseList(), fetchSummary()])
  } finally {
    saving.value = false
  }
}

function handleDelete(record) {
  Modal.confirm({
    title: '确认删除',
    content: `确认删除「${record.question}」吗？删除后这条不再参与 recall@5。`,
    okText: '确认',
    cancelText: '取消',
    async onOk() {
      deleteLoading[record.id] = true
      try {
        await deleteEvalCase(record.id)
        message.success('删除成功')
        if (caseList.value.length === 1 && pagination.current > 1) {
          pagination.current -= 1
        }
        await Promise.all([fetchCaseList(), fetchSummary()])
      } finally {
        deleteLoading[record.id] = false
      }
    },
  })
}

async function handleRun() {
  running.value = true
  try {
    latestRun.value = await startEvalRun()
    startPoll()
  } catch {
    running.value = false
  }
}

onMounted(async () => {
  await Promise.all([fetchSummary(), fetchCaseList(), fetchLatestRun()])
})

onUnmounted(stopPoll)
</script>

<template>
  <div>
    <PageHead
      kicker="评测"
      title="评测集"
      note="题目按三类标注。recall@5 看正确片段有没有进 Top5，再按分类看命中率。"
    >
      <a-space>
        <a-button @click="openCreate">录入评测题</a-button>
        <a-button type="primary" :loading="running" @click="handleRun">
          {{ running ? '评测进行中' : '跑一轮 recall@5' }}
        </a-button>
      </a-space>
    </PageHead>

    <div v-if="summary" class="summary-row">
      <div class="summary-card">
        <span>题目</span>
        <strong>{{ summary.total }}</strong>
      </div>
      <div class="summary-card">
        <span>流程咨询</span>
        <strong>{{ summary.processCount }}</strong>
      </div>
      <div class="summary-card">
        <span>精确标识</span>
        <strong>{{ summary.identifierCount }}</strong>
      </div>
      <div class="summary-card">
        <span>口语表述</span>
        <strong>{{ summary.colloquialCount }}</strong>
      </div>
      <div class="summary-card">
        <span>工程师日常 / 场景构造</span>
        <strong>{{ summary.engineerCount }} / {{ summary.constructedCount }}</strong>
      </div>
    </div>

    <div v-if="latestRun" class="run-panel">
      <div class="run-head">
        <strong>最近一轮</strong>
        <span>{{ latestRun.status === 'running' ? latestRun.message : formatTime(latestRun.finishTime || latestRun.createTime) }}</span>
      </div>
      <a-progress
        v-if="latestRun.status === 'running'"
        :percent="latestRun.total ? Math.round((latestRun.finished / latestRun.total) * 100) : 0"
      />
      <div v-else class="metric-row">
        <div class="metric-card">
          <span>混合检索 recall@5</span>
          <strong>{{ pct(latestRun.recallAt5) }}</strong>
          <em>{{ latestRun.hitCount || 0 }} / {{ latestRun.total || 0 }}</em>
        </div>
        <div class="metric-card">
          <span>纯向量 recall@5</span>
          <strong>{{ pct(latestRun.denseRecallAt5) }}</strong>
          <em>对照第一版稠密检索</em>
        </div>
        <div class="metric-card">
          <span>流程咨询</span>
          <strong>{{ pct(latestRun.processRecall) }}</strong>
        </div>
        <div class="metric-card">
          <span>精确标识</span>
          <strong>{{ pct(latestRun.identifierRecall) }}</strong>
          <em>纯向量 {{ pct(latestRun.denseIdentifierRecall) }}</em>
        </div>
        <div class="metric-card">
          <span>口语表述</span>
          <strong>{{ pct(latestRun.colloquialRecall) }}</strong>
        </div>
      </div>
      <p v-if="latestRun.status === 'failed'" class="fail-text">{{ latestRun.message }}</p>
    </div>

    <div v-if="missItems.length" class="miss-panel">
      <h3>未进入 Top5 的题</h3>
      <div v-for="item in missItems" :key="item.code" class="miss-card">
        <div class="miss-head">
          <strong>{{ item.code }} · {{ categoryText(item.category) }}</strong>
          <span>{{ item.documentCode }}</span>
        </div>
        <p>{{ item.question }}</p>
        <p class="gold">标准片段：{{ item.goldSnippet }}</p>
        <p class="top-line">
          Top5：
          <span v-for="hit in item.topHits" :key="item.code + '-' + hit.rank">
            #{{ hit.rank }} {{ hit.documentCode || '未编号' }}
          </span>
        </p>
      </div>
    </div>

    <div class="search-area">
      <a-form layout="inline" :model="searchForm" @finish="handleSearch">
        <a-form-item label="关键词">
          <a-input v-model:value="searchForm.keyword" placeholder="编号、问题、SOP 或片段" allow-clear />
        </a-form-item>
        <a-form-item label="分类">
          <a-select
            v-model:value="searchForm.category"
            allow-clear
            placeholder="全部"
            style="width: 140px"
            :options="categoryOptions"
          />
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit">搜索</a-button>
          <a-button style="margin-left: 8px" @click="handleReset">重置</a-button>
        </a-form-item>
      </a-form>
    </div>

    <a-table
      :columns="columns"
      :data-source="caseList"
      :loading="loading"
      :pagination="pagination"
      :scroll="{ x: 1200 }"
      row-key="id"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'category'">
          {{ categoryText(record.category) }}
        </template>
        <template v-else-if="column.key === 'source'">
          {{ sourceText(record.source) }}
        </template>
        <template v-else-if="column.key === 'goldSnippet'">
          <span class="snippet-cell">{{ record.goldSnippet }}</span>
        </template>
        <template v-else-if="column.key === 'action'">
          <a-button type="link" @click="openEdit(record)">编辑</a-button>
          <a-button type="link" danger :loading="deleteLoading[record.id]" @click="handleDelete(record)">
            删除
          </a-button>
        </template>
      </template>
    </a-table>

    <a-modal
      v-model:open="editorOpen"
      :title="editingId ? '编辑评测题' : '录入评测题'"
      :confirm-loading="saving"
      ok-text="保存"
      cancel-text="取消"
      width="640px"
      @ok="handleSave"
    >
      <a-form layout="vertical">
        <a-form-item label="编号">
          <a-input v-model:value="editorForm.code" placeholder="可不填，系统会自动生成" />
        </a-form-item>
        <a-form-item label="问题" required>
          <a-input v-model:value="editorForm.question" placeholder="例如：那个胶水怎么涂" />
        </a-form-item>
        <a-form-item label="分类" required>
          <a-select v-model:value="editorForm.category" :options="categoryOptions" />
        </a-form-item>
        <a-form-item label="来源">
          <a-select
            v-model:value="editorForm.source"
            :options="[
              { value: 'engineer', label: '工程师日常' },
              { value: 'constructed', label: '场景构造' },
            ]"
          />
        </a-form-item>
        <a-form-item label="目标 SOP" required>
          <a-input v-model:value="editorForm.documentCode" placeholder="例如：SOP-UF-002" />
        </a-form-item>
        <a-form-item label="章节">
          <a-input v-model:value="editorForm.sectionNo" placeholder="例如：5.2" />
        </a-form-item>
        <a-form-item label="标准片段" required>
          <a-textarea v-model:value="editorForm.goldSnippet" :rows="3" placeholder="写正确的 SOP 原文片段" />
        </a-form-item>
        <a-form-item label="命中关键词" required>
          <a-input v-model:value="editorForm.mustContain" placeholder="Top5 片段里必须出现，多个用逗号分隔" />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<style scoped>
.summary-row,
.metric-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.summary-card,
.metric-card {
  min-width: 140px;
  padding: 12px 14px;
  background: #fafafa;
  border-radius: 8px;
}

.summary-card span,
.metric-card span,
.metric-card em {
  display: block;
  color: #8c8c8c;
  font-size: 12px;
}

.summary-card strong,
.metric-card strong {
  display: block;
  margin-top: 4px;
  font-size: 22px;
}

.run-panel,
.miss-panel {
  margin-bottom: 16px;
}

.run-head,
.miss-head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 8px;
}

.miss-card {
  padding: 10px 0;
  border-bottom: 1px solid #f0f0f0;
}

.gold,
.top-line,
.fail-text {
  color: #595959;
}

.search-area {
  margin: 16px 0;
}

.snippet-cell {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
</style>
