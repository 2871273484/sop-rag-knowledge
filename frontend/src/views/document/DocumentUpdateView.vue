<script setup>
import { onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { InboxOutlined } from '@ant-design/icons-vue'
import {
  listDocumentInbox,
  listDocumentUpdateLogs,
  scanDocumentInbox,
  uploadAndUpdateDocument,
} from '../../api/documentUpdate'
import PageHead from '../../components/PageHead.vue'
import { formatTime } from '../../utils/format'

const uploading = ref(false)
const scanning = ref(false)
const fileList = ref([])
const inbox = ref([])
const logs = ref([])
const lastResult = ref(null)

const inboxColumns = [
  { title: '文件名', dataIndex: 'fileName', key: 'fileName' },
  { title: '类型', dataIndex: 'fileType', key: 'fileType', width: 90 },
  { title: '大小', dataIndex: 'fileSize', key: 'fileSize', width: 120 },
  { title: '放入时间', dataIndex: 'lastModified', key: 'lastModified', width: 180 },
]

const logColumns = [
  { title: '编号', dataIndex: 'documentCode', key: 'documentCode', width: 140 },
  { title: '文件', dataIndex: 'fileName', key: 'fileName' },
  { title: '动作', dataIndex: 'action', key: 'action', width: 90 },
  { title: '状态', dataIndex: 'status', key: 'status', width: 90 },
  { title: '说明', dataIndex: 'message', key: 'message' },
  { title: '时间', dataIndex: 'createTime', key: 'createTime', width: 180 },
]

function beforeUpload(file) {
  const name = (file.name || '').toLowerCase()
  if (!name.endsWith('.docx') && !name.endsWith('.pdf')) {
    message.error('仅支持 Word（.docx）和 PDF 文件')
    return false
  }
  fileList.value = [file]
  return false
}

async function refresh() {
  inbox.value = (await listDocumentInbox()) || []
  logs.value = (await listDocumentUpdateLogs(20)) || []
}

async function handleUpload() {
  const file = fileList.value[0]
  if (!file) {
    message.warning('请先选择要更新的 SOP 文件')
    return
  }
  uploading.value = true
  try {
    lastResult.value = await uploadAndUpdateDocument(file)
    if (lastResult.value?.status === 'failed') {
      message.error(lastResult.value.message || '更新失败')
    } else {
      message.success(lastResult.value?.message || '更新完成')
    }
    fileList.value = []
    await refresh()
  } finally {
    uploading.value = false
  }
}

async function handleScan() {
  scanning.value = true
  try {
    const result = await scanDocumentInbox()
    lastResult.value = result
    message.success(`扫描完成：更新 ${result.updated}，新入库 ${result.ingested}，跳过 ${result.skipped}，失败 ${result.failed}`)
    await refresh()
  } finally {
    scanning.value = false
  }
}

function formatSize(size) {
  if (!size) return '—'
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / 1024 / 1024).toFixed(1)} MB`
}

onMounted(refresh)
</script>

<template>
  <div>
    <PageHead
      kicker="知识库"
      title="文档更新"
      note="把改好的 SOP 丢进指定目录，或在这里上传。系统按编号替换旧向量，夜里 2 点也会自动扫一遍。"
    >
      <a-button :loading="scanning" @click="handleScan">立即扫描目录</a-button>
    </PageHead>

    <a-upload-dragger
      :file-list="fileList"
      :before-upload="beforeUpload"
      :max-count="1"
      accept=".docx,.pdf"
    >
      <p class="ant-upload-drag-icon">
        <InboxOutlined />
      </p>
      <p class="ant-upload-text">上传更新后的 SOP</p>
      <p class="ant-upload-hint">同一编号会删掉旧 chunk 和向量，再写入新版本。更新过程中这份文档暂时检索不到。</p>
    </a-upload-dragger>
    <a-button type="primary" :loading="uploading" style="margin: 16px 0" @click="handleUpload">
      上传并更新
    </a-button>

    <a-alert
      v-if="lastResult?.message"
      :type="lastResult.status === 'failed' ? 'error' : 'info'"
      :message="lastResult.message"
      show-icon
      style="margin-bottom: 16px"
    />

    <h3>更新目录</h3>
    <a-table
      row-key="fileName"
      :columns="inboxColumns"
      :data-source="inbox"
      :pagination="false"
      size="small"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'fileType'">{{ (record.fileType || '').toUpperCase() }}</template>
        <template v-else-if="column.key === 'fileSize'">{{ formatSize(record.fileSize) }}</template>
        <template v-else-if="column.key === 'lastModified'">{{ formatTime(record.lastModified) }}</template>
      </template>
    </a-table>

    <h3 style="margin-top: 24px">最近更新记录</h3>
    <a-table
      row-key="id"
      :columns="logColumns"
      :data-source="logs"
      :pagination="false"
      size="small"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'createTime'">{{ formatTime(record.createTime) }}</template>
      </template>
    </a-table>
  </div>
</template>
