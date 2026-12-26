<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message, Modal } from 'ant-design-vue'
import { Icon } from '@iconify/vue'
import upload from '@iconify-icons/ph/cloud-arrow-up'
import { deleteDocument, listDocumentByPage, updateDocumentAcl, vectorizeDocument } from '../../api/document'
import PageHead from '../../components/PageHead.vue'
import RecordTable from '../../components/RecordTable.vue'
import { formatTime, JOB_ROLE_OPTIONS } from '../../utils/format'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const user = useUserStore()
const loading = ref(false)
const documentList = ref([])
const deleteLoading = reactive({})
const vectorLoading = reactive({})
const aclLoading = reactive({})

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
  { title: '文档名称与版本', dataIndex: 'title', key: 'title' },
  { title: '类型', dataIndex: 'fileType', key: 'fileType', width: 92 },
  { title: '结构块 / 切块', key: 'chunkCount', width: 130 },
  { title: '向量状态', dataIndex: 'vectorStatus', key: 'vectorStatus', width: 114 },
  { title: '可见岗位', key: 'jobRoles', width: 280 },
  { title: '解析时间', dataIndex: 'createTime', key: 'createTime', width: 160 },
  { title: '操作', key: 'action', width: 142 },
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

async function handleAclChange(record, jobRoles) {
  aclLoading[record.id] = true
  try {
    await updateDocumentAcl(record.id, jobRoles)
    record.jobRoles = [...jobRoles]
    message.success('可见岗位已更新')
  } finally {
    aclLoading[record.id] = false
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
      title="文档列表"
      :note="user.isAdmin ? '勾选可见岗位，再查版本和入库状态。' : '只显示你岗位能看的 SOP。'"
    >
      <a-button v-if="user.isAdmin" type="primary" @click="router.push('/document/parse')"><Icon :icon="upload" />上传文档</a-button>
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

    <RecordTable
      row-key="id"
      :columns="columns"
      :data-source="documentList"
      :loading="loading"
      :pagination="pagination"
      :scroll="{ x: 1135 }"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'title'">
          <router-link :to="`/document/${record.id}`">{{ record.title || record.fileName || '—' }}</router-link>
          <small>{{ record.documentCode || '—' }} · {{ record.version || '—' }}</small>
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
          {{ record.blockCount ?? '—' }} / {{ record.chunkCount || 0 }}
        </template>
        <template v-else-if="column.key === 'jobRoles'">
          <a-checkbox-group
            v-if="user.isAdmin"
            :value="record.jobRoles || []"
            :disabled="aclLoading[record.id]"
            @change="(values) => handleAclChange(record, values)"
          >
            <a-checkbox v-for="item in JOB_ROLE_OPTIONS" :key="item.value" :value="item.value">
              {{ item.label }}
            </a-checkbox>
          </a-checkbox-group>
          <span v-else>{{ (record.jobRoles || []).map((role) => JOB_ROLE_OPTIONS.find((item) => item.value === role)?.label || role).join('、') || '未授权' }}</span>
        </template>
        <template v-else-if="column.key === 'createTime'">
          {{ formatTime(record.createTime) }}
        </template>
        <template v-else-if="column.key === 'action'">
          <a-button type="link" size="small" @click="router.push(`/document/${record.id}`)">
            详情
          </a-button>
          <a-button
            v-if="user.isAdmin && needsRetry(record)"
            type="link"
            size="small"
            :loading="vectorLoading[record.id]"
            @click="handleRetry(record)"
          >
            重试入库
          </a-button>
          <a-button
            v-if="user.isAdmin"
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
    </RecordTable>
  </div>
</template>

<style scoped>
small { display: block; margin-top: 5px; color: var(--muted); }
a { font-size: 15px; font-weight: 600; }
</style>
