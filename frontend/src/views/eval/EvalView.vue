<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { Icon } from '@iconify/vue'
import plus from '@iconify-icons/ph/plus'
import play from '@iconify-icons/ph/play-fill'
import down from '@iconify-icons/ph/caret-down'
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
import RecordTable from '../../components/RecordTable.vue'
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
const view = ref('report')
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
  { title: '问题', dataIndex: 'question', key: 'question', width: 200 },
  { title: '分类与来源', dataIndex: 'category', key: 'category', width: 115 },
  { title: '目标 SOP', dataIndex: 'documentCode', key: 'documentCode', width: 120 },
  { title: '标准片段', dataIndex: 'goldSnippet', key: 'goldSnippet' },
  { title: '操作', key: 'action', width: 125 },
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

const comparison = computed(() => {
  const run = latestRun.value
  if (run?.recallAt5 == null || run.denseRecallAt5 == null) return ''
  const delta = (run.recallAt5 - run.denseRecallAt5) * 100
  if (Math.abs(delta) < 0.05) return '与纯向量持平'
  return `比纯向量${delta > 0 ? '高' : '低'} ${Math.abs(delta).toFixed(1)} 个百分点`
})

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
    view.value = 'cases'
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
    view.value = 'report'
    startPoll()
  } catch {
    running.value = false
  }
}

onMounted(async () => {
  await Promise.all([fetchSummary(), fetchCaseList(), fetchLatestRun()])
  if (!latestRun.value) view.value = 'cases'
})

onUnmounted(stopPoll)
</script>

<template>
  <div>
    <PageHead
      title="评测集"
      note="检查目标片段能否进入前 5 名。"
    >
      <a-space>
        <a-button @click="openCreate"><Icon :icon="plus" />录入评测题</a-button>
        <a-button type="primary" :loading="running" @click="handleRun">
          <Icon v-if="!running" :icon="play" />{{ running ? '评测进行中' : '开始评测' }}
        </a-button>
      </a-space>
    </PageHead>

    <div class="views">
      <button :aria-pressed="view === 'report'" @click="view = 'report'">最近评测</button>
      <button :aria-pressed="view === 'cases'" @click="view = 'cases'">评测题库 <span>{{ summary?.total }}</span></button>
      <time v-if="view === 'report' && latestRun">{{ formatTime(latestRun.finishTime || latestRun.createTime) }}</time>
    </div>

    <section v-if="view === 'report'">
      <a-empty v-if="!latestRun" description="还没有评测记录" />
      <div v-else-if="running" class="surface progress" role="status">
        正在评测 · {{ latestRun.finished }} / {{ latestRun.total }}
        <a-progress :percent="latestRun.total ? Math.round(latestRun.finished / latestRun.total * 100) : 0" />
      </div>
      <a-alert v-else-if="latestRun.status === 'failed'" type="error" :message="latestRun.message || '评测失败，请重试'" />
      <template v-else>
        <div class="analysis">
          <section class="surface score">
            <div class="ring" :style="{ '--ratio': `${(latestRun.recallAt5 || 0) * 100}%` }">
              <div><strong>{{ pct(latestRun.recallAt5) }}</strong>Recall@5</div>
            </div>
            <div>
              <h3>混合检索</h3>
              <div class="hits">命中 <b>{{ latestRun.hitCount }}</b> / {{ latestRun.total }} 题</div>
              <div class="compare">{{ comparison }}</div>
            </div>
            <footer>纯向量 <b>{{ pct(latestRun.denseRecallAt5) }}</b> <span /> 纯稀疏 <b>{{ pct(latestRun.sparseRecallAt5) }}</b></footer>
          </section>
          <section class="surface categories">
            <h3>分类命中率</h3>
            <div v-for="opt in categoryOptions" :key="opt.value" class="metric">
              {{ opt.label }}
              <div class="track"><div :style="{ width: pct(latestRun[opt.value + 'Recall']) }" /></div>
              <b>{{ pct(latestRun[opt.value + 'Recall']) }}</b>
            </div>
            <footer>精确标识 · 纯向量 {{ pct(latestRun.denseIdentifierRecall) }}</footer>
          </section>
        </div>
        <section class="surface misses">
          <h3>未命中 <span>{{ missItems.length }}</span></h3>
          <p v-if="!missItems.length">全部目标片段都进入了前 5 名。</p>
          <details v-for="item in missItems" :key="item.code">
            <summary>
              <span class="category">{{ categoryText(item.category) }}</span>
              <strong>{{ item.question }}</strong>
              <span class="code">{{ item.documentCode }}</span>
              <Icon :icon="down" width="17" />
            </summary>
            <div class="gold">标准片段 · {{ item.code }}<p>{{ item.goldSnippet }}</p></div>
            <h4>实际召回 · Top 5</h4>
            <p v-if="!item.topHits?.length">没有召回片段</p>
            <div v-for="hit in item.topHits" :key="hit.rank" class="result">
              <b>#{{ hit.rank }}　{{ hit.documentCode || '未编号' }} {{ hit.sectionNo }}</b>
              <p>{{ hit.content }}</p>
            </div>
          </details>
        </section>
      </template>
    </section>
    <section v-else>
      <div v-if="summary" class="breakdown">
        <span v-for="opt in categoryOptions" :key="opt.value">{{ opt.label }} <b>{{ summary[opt.value + 'Count'] }}</b></span>
        <span>工程师日常 <b>{{ summary.engineerCount }}</b></span>
        <span>场景构造 <b>{{ summary.constructedCount }}</b></span>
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

    <RecordTable
      :columns="columns"
      :data-source="caseList"
      :loading="loading"
      :pagination="pagination"
      :scroll="{ x: 810 }"
      row-key="id"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'question'">
          <strong>{{ record.question }}</strong>
          <small>{{ record.code }}</small>
        </template>
        <template v-else-if="column.key === 'category'">
          <span class="category">{{ categoryText(record.category) }}</span>
          <small>{{ sourceText(record.source) }}</small>
        </template>
        <template v-else-if="column.key === 'goldSnippet'">
          <span class="snippet-cell" :title="record.goldSnippet">{{ record.goldSnippet }}</span>
        </template>
        <template v-else-if="column.key === 'action'">
          <a-button type="link" @click="openEdit(record)">编辑</a-button>
          <a-button type="link" danger :loading="deleteLoading[record.id]" @click="handleDelete(record)">
            删除
          </a-button>
        </template>
      </template>
    </RecordTable>
    </section>

    <a-modal
      v-model:open="editorOpen"
      :title="editingId ? '编辑评测题' : '录入评测题'"
      :confirm-loading="saving"
      ok-text="保存"
      cancel-text="取消"
      width="640px"
      @ok="handleSave"
    >
      <a-form layout="vertical" class="case-form">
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
.views, .breakdown, footer { display: flex; align-items: center; gap: 24px; color: var(--muted); }
.views { border-bottom: 1px solid var(--line); margin-bottom: 22px; }
.views button { padding: 0 0 13px; border: 0; background: none; font-size: 15px; border-bottom: 3px solid transparent; }
.views button[aria-pressed=true] { color: var(--teal); border-color: var(--teal); font-weight: 650; }
.views button:hover { color: var(--teal); }
time { margin: 0 0 12px auto; font-size: 13px; }
.analysis { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.16fr); gap: 20px; margin-bottom: 22px; }
.surface { padding: clamp(18px, 2vw, 32px); }
.score {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 16px clamp(16px, 2vw, 32px);
  align-items: center;
  background: radial-gradient(ellipse at 0 0,#d8f3eb,transparent 75%), var(--paper);
}
.ring { width: clamp(110px, 10vw, 154px); aspect-ratio: 1; border-radius: 50%; padding: 10px; background: conic-gradient(#149782, var(--teal) var(--ratio), #d0e6df var(--ratio)); }
.ring div { height: 100%; display: flex; justify-content: center; align-items: center; flex-direction: column; border-radius: 50%; background: linear-gradient(120deg,#eaf8f4,#fff); color: var(--muted); font-size: 12px; }
.ring strong { font-size: clamp(23px, 2vw, 34px); line-height: 1.34; letter-spacing: -.04em; color: #095e54; }
.score h3 { margin-bottom: 5px; }
.hits { color: var(--muted); }
.hits b { font-size: 22px; color: var(--ink); }
.compare { color: var(--teal); margin-top: 6px; font-size: 13px; }
footer { border-top: 1px solid var(--line); padding-top: 15px; grid-column: 1 / -1; gap: 9px; font-size: 13px; }
footer span { height: 14px; border-left: 1px solid var(--line); margin-inline: 6px; }
footer b, .breakdown b { color: var(--ink); }
.categories { display: flex; flex-direction: column; gap: 12px; }
.categories h3 { margin-bottom: 2px; }
.categories footer { margin-top: auto; }
.metric { display: grid; grid-template-columns: auto 1fr 54px; align-items: center; gap: 16px; }
.metric b { text-align: right; }
.track { height: 9px; border-radius: 8px; background: #e6eeeb; }
.track div { height: 100%; background: linear-gradient(90deg, #097c70, #44b09b); border-radius: inherit; }
.misses h3 span, .views button span { font-size: 13px; margin-left: 4px; border-radius: 7px; padding: 2px 8px; background: #e4efeb; color: var(--teal); }
.misses h3 span { background: #fff0df; color: #a55319; }
.misses { padding-bottom: 10px; }
details { border-top: 1px solid var(--line); overflow-wrap: anywhere; }
summary { display: flex; align-items: center; list-style: none; gap: 16px; min-height: 68px; padding: 12px 0; }
summary strong { font-size: 15px; font-weight: 550; }
summary:hover, details[open] summary { color: var(--teal); }
details[open] summary svg { transform: rotate(180deg); }
.category { flex: none; background: #edf5f2; color: #37635c; font-size: 13px; padding: 4px 9px; border-radius: 6px; }
.code { margin-left: auto; color: var(--muted); font: 13px Consolas, monospace; }
.gold { border-radius: 10px; background: linear-gradient(112deg,#e9f6f2,#f6faf8); padding: 14px; color: var(--teal); }
.gold p, .result p { margin: 5px 0 0; color: var(--ink); white-space: pre-wrap; line-height: 1.8; }
h4 { margin-top: 20px; }
.result { padding: 10px 12px 18px; font-size: 14px; color: var(--muted); }
.breakdown { flex-wrap: wrap; gap: 10px 24px; margin-bottom: 16px; }
.breakdown b { margin-left: 5px; }
small { display: block; color: var(--muted); margin-top: 6px; }
.case-form { display: grid; grid-template-columns: 1fr 1.3fr; column-gap: 16px; }
.case-form > :nth-last-child(-n+2) { grid-column: 1 / -1; }
@media (max-width: 880px) {
  .analysis { grid-template-columns: minmax(0, 1fr); gap: 14px; }
}
@media (max-width: 580px) {
  .case-form { display: block; }
  .score { padding: 15px; gap: 14px; }
  .ring { width: 100px; padding: 8px; }
  .views { gap: 14px; flex-wrap: wrap; }
  time { font-size: 11px; }
  summary { display: grid; grid-template-columns: auto 1fr auto; gap: 8px; }
  summary strong { grid-column: 1 / 3; grid-row: 2; }
  .code { margin: 0; }
}

.snippet-cell {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
</style>
