<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message, Modal } from 'ant-design-vue'
import { deleteDocument, listDocumentByPage, vectorizeDocument } from '../../api/document'
import PageHead from '../../components/PageHead.vue'
import { formatTime } from '../../utils/format'

const router = useRouter()
const loading = ref(false)
const documentList = ref([])
const deleteLoading = reactive({})
const vectorLoading = reactive({})

const vectorStatusLabel = {
  pending: '待向量化',
  processing: '向量化中',
  ready: '已入库',
  failed: '失败',
}

const vectorStatusColor = {
  pending: 'default',
  processing: 'blue',
  ready: 'green',
  failed: 'red',
}

const searchForm = reactive({
  keyword: '',
  fileType: undefined,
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
  { title: '编号', dataIndex: 'documentCode', key: 'documentCode', width: 140 },
  { title: '文件名称', dataIndex: 'title', key: 'title' },
  { title: '版本', dataIndex: 'version', key: 'version', width: 100 },
  { title: '类型', dataIndex: 'fileType', key: 'fileType', width: 90 },
  { title: '结构块', dataIndex: 'blockCount', key: 'blockCount', width: 90 },
  { title: '向量', dataIndex: 'vectorStatus', key: 'vectorStatus', width: 120 },
  { title: '切块', dataIndex: 'chunkCount', key: 'chunkCount', width: 80 },
  { title: '解析时间', dataIndex: 'createTime', key: 'createTime', width: 170 },
  { title: '操作', key: 'action', width: 180 },
]

async function fetchDocumentList() {
  loading.value = true
  try {
    const page = await listDocumentByPage({
      current: pagination.current,
      pageSize: pagination.pageSize,
      keyword: searchForm.keyword,
      fileType: searchForm.fileType,
    })
    documentList.value = page?.records || []
    pagination.total = Number(page?.total || 0)
  } catch {
    documentList.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.current = 1
  fetchDocumentList()
}

function handleReset() {
  searchForm.keyword = ''
  searchForm.fileType = undefined
  pagination.current = 1
  fetchDocumentList()
}

function handleTableChange(pag) {
  pagination.current = pag.current
  pagination.pageSize = pag.pageSize
  fetchDocumentList()
}

function needsRetry(record) {
  return record.vectorStatus === 'failed' || record.vectorStatus === 'pending'
}

async function handleRetry(record) {
  vectorLoading[record.id] = true
  try {
    const result = await vectorizeDocument(record.id)
    message.success(`已写入 ${result.childCount} 个子块的稠密+稀疏向量`)
    fetchDocumentList()
  } finally {
    vectorLoading[record.id] = false
  }
}

function handleDelete(record) {
  Modal.confirm({
    title: '确认删除',
    content: `确认删除「${record.title || record.fileName}」吗？解析结果会一起去掉。`,
    okText: '确认',
    cancelText: '取消',
    async onOk() {
      deleteLoading[record.id] = true
      try {
        await deleteDocument(record.id)
        message.success('删除成功')
        if (documentList.value.length === 1 && pagination.current > 1) {
          pagination.current -= 1
        }
        fetchDocumentList()
      } finally {
        deleteLoading[record.id] = false
      }
    },
  })
}

onMounted(fetchDocumentList)
</script>

<template>
  <div>
    <PageHead
      kicker="知识库"
      title="文档列表"
      note="上传完成后会直接写入 BGE-M3 稠密和稀疏两路向量。"
    >
      <a-button type="primary" @click="router.push('/document/parse')">去上传</a-button>
    </PageHead>

    <div class="search-area">
      <a-form layout="inline" :model="searchForm" @finish="handleSearch">
        <a-form-item label="关键词">
          <a-input
            v-model:value="searchForm.keyword"
            placeholder="编号、名称或文件名"
            allow-clear
          />
        </a-form-item>
        <a-form-item label="类型">
          <a-select
            v-model:value="searchForm.fileType"
            allow-clear
            placeholder="全部"
            style="width: 120px"
          >
            <a-select-option value="docx">Word</a-select-option>
            <a-select-option value="pdf">PDF</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit">搜索</a-button>
          <a-button style="margin-left: 8px" @click="handleReset">重置</a-button>
        </a-form-item>
      </a-form>
    </div>

    <a-table
      row-key="id"
      :columns="columns"
      :data-source="documentList"
      :loading="loading"
      :pagination="pagination"
      :scroll="{ x: 1100 }"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'documentCode'">
          {{ record.documentCode || '—' }}
        </template>
        <template v-else-if="column.key === 'title'">
          {{ record.title || record.fileName || '—' }}
        </template>
        <template v-else-if="column.key === 'version'">
          {{ record.version || '—' }}
        </template>
        <template v-else-if="column.key === 'fileType'">
          <a-tag>{{ (record.fileType || '').toUpperCase() || '—' }}</a-tag>
        </template>
        <template v-else-if="column.key === 'vectorStatus'">
          <a-tag :color="vectorStatusColor[record.vectorStatus] || 'default'">
            {{ vectorStatusLabel[record.vectorStatus] || record.vectorStatus || '待向量化' }}
          </a-tag>
        </template>
        <template v-else-if="column.key === 'chunkCount'">
          {{ record.chunkCount || 0 }}
        </template>
        <template v-else-if="column.key === 'createTime'">
          {{ formatTime(record.createTime) }}
        </template>
        <template v-else-if="column.key === 'action'">
          <a-button type="link" size="small" @click="router.push(`/document/${record.id}`)">
            详情
          </a-button>
          <a-button
            v-if="needsRetry(record)"
            type="link"
            size="small"
            :loading="vectorLoading[record.id]"
            @click="handleRetry(record)"
          >
            重试入库
          </a-button>
          <a-button
            type="link"
            size="small"
            danger
            :disabled="deleteLoading[record.id]"
            @click="handleDelete(record)"
          >
            删除
          </a-button>
        </template>
      </template>
    </a-table>
  </div>
</template>

<style scoped>
.search-area {
  margin-bottom: 16px;
}
</style>
