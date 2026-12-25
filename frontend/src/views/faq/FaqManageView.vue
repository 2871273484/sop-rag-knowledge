<script setup>
import { onMounted, reactive, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { Icon } from '@iconify/vue'
import plus from '@iconify-icons/ph/plus'
import { addFaq, deleteFaq, listFaqByPage, updateFaq } from '../../api/faq'
import PageHead from '../../components/PageHead.vue'
import RecordTable from '../../components/RecordTable.vue'
import { formatTime } from '../../utils/format'

const loading = ref(false)
const saving = ref(false)
const faqList = ref([])
const editorOpen = ref(false)
const editingId = ref(null)
const deleteLoading = reactive({})

const searchForm = reactive({
  keyword: '',
})

const editorForm = reactive({
  code: '',
  question: '',
  answer: '',
})

const pagination = reactive({
  current: 1,
  pageSize: 10,
  total: 0,
  showSizeChanger: true,
  pageSizeOptions: ['5', '10', '20'],
  showTotal: (total) => `共 ${total} 条`,
})

const columns = [
  { title: '问题与编号', dataIndex: 'question', key: 'question', width: 196 },
  { title: '答案', dataIndex: 'answer', key: 'answer' },
  { title: '向量', dataIndex: 'embedded', key: 'embedded', width: 100 },
  { title: '更新时间', dataIndex: 'updateTime', key: 'updateTime', width: 158 },
  { title: '操作', key: 'action', width: 125 },
]

async function fetchFaqList() {
  loading.value = true
  try {
    const page = await listFaqByPage({
      current: pagination.current,
      pageSize: pagination.pageSize,
      keyword: searchForm.keyword,
    })
    faqList.value = page?.records || []
    pagination.total = Number(page?.total || 0)
  } catch {
    faqList.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.current = 1
  fetchFaqList()
}

function handleReset() {
  searchForm.keyword = ''
  pagination.current = 1
  fetchFaqList()
}

function handleTableChange(pag) {
  pagination.current = pag.current
  pagination.pageSize = pag.pageSize
  fetchFaqList()
}

function openCreate() {
  editingId.value = null
  editorForm.code = ''
  editorForm.question = ''
  editorForm.answer = ''
  editorOpen.value = true
}

function openEdit(record) {
  editingId.value = record.id
  editorForm.code = record.code || ''
  editorForm.question = record.question || ''
  editorForm.answer = record.answer || ''
  editorOpen.value = true
}

async function handleSave() {
  const question = editorForm.question.trim()
  const answer = editorForm.answer.trim()
  if (!question || !answer) {
    message.warning('请填写问题和答案')
    return
  }
  saving.value = true
  try {
    const payload = {
      code: editorForm.code.trim(),
      question,
      answer,
    }
    if (editingId.value) {
      await updateFaq({ id: editingId.value, ...payload })
      message.success('FAQ 已更新')
    } else {
      await addFaq(payload)
      message.success('FAQ 已录入')
    }
    editorOpen.value = false
    fetchFaqList()
  } finally {
    saving.value = false
  }
}

function handleDelete(record) {
  Modal.confirm({
    title: '确认删除',
    content: `确认删除「${record.question}」吗？删除后这条问答不再参与前置检索。`,
    okText: '确认',
    cancelText: '取消',
    async onOk() {
      deleteLoading[record.id] = true
      try {
        await deleteFaq(record.id)
        message.success('删除成功')
        if (faqList.value.length === 1 && pagination.current > 1) {
          pagination.current -= 1
        }
        fetchFaqList()
      } finally {
        deleteLoading[record.id] = false
      }
    },
  })
}

onMounted(fetchFaqList)
</script>

<template>
  <div>
    <PageHead
      title="FAQ 管理"
      note="命中常见问题时，直接返回标准答案。"
    >
      <a-button type="primary" @click="openCreate"><Icon :icon="plus" />录入问答</a-button>
    </PageHead>

    <div class="search-area">
      <a-form layout="inline" :model="searchForm" @finish="handleSearch">
        <a-form-item label="关键词">
          <a-input v-model:value="searchForm.keyword" placeholder="编号、问题或答案" allow-clear />
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit">搜索</a-button>
          <a-button style="margin-left: 8px" @click="handleReset">重置</a-button>
        </a-form-item>
      </a-form>
    </div>

    <RecordTable
      :columns="columns"
      :data-source="faqList"
      :loading="loading"
      :pagination="pagination"
      :scroll="{ x: 840 }"
      row-key="id"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'question'">
          <strong>{{ record.question }}</strong>
          <small>{{ record.code }}</small>
        </template>
        <template v-else-if="column.key === 'answer'">
          <span class="answer-cell" :title="record.answer">{{ record.answer }}</span>
        </template>
        <template v-else-if="column.key === 'embedded'">
          <a-tag :color="record.embedded ? 'green' : 'default'">
            {{ record.embedded ? '已就绪' : '待编码' }}
          </a-tag>
        </template>
        <template v-else-if="column.key === 'updateTime'">
          {{ formatTime(record.updateTime || record.createTime) }}
        </template>
        <template v-else-if="column.key === 'action'">
          <a-button type="link" @click="openEdit(record)">编辑</a-button>
          <a-button type="link" danger :loading="deleteLoading[record.id]" @click="handleDelete(record)">
            删除
          </a-button>
        </template>
      </template>
    </RecordTable>

    <a-modal
      v-model:open="editorOpen"
      :title="editingId ? '编辑 FAQ' : '录入 FAQ'"
      :confirm-loading="saving"
      ok-text="保存"
      cancel-text="取消"
      @ok="handleSave"
    >
      <a-form layout="vertical">
        <a-form-item label="编号">
          <a-input v-model:value="editorForm.code" placeholder="可不填，系统会自动生成" />
        </a-form-item>
        <a-form-item label="问题" required>
          <a-input v-model:value="editorForm.question" placeholder="例如：那个胶水怎么涂" />
        </a-form-item>
        <a-form-item label="答案" required>
          <a-textarea
            v-model:value="editorForm.answer"
            :rows="6"
            placeholder="按 SOP 原文写标准答案，参数带单位"
          />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<style scoped>
small { display: block; margin-top: 5px; color: var(--muted); }

.answer-cell {
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
</style>
