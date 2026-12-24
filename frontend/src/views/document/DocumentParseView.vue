<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { InboxOutlined } from '@ant-design/icons-vue'
import { parseDocument } from '../../api/document'
import DocumentResultPanel from '../../components/DocumentResultPanel.vue'
import PageHead from '../../components/PageHead.vue'

const router = useRouter()
const parsing = ref(false)
const fileList = ref([])
const result = ref(null)

function beforeUpload(file) {
  const name = (file.name || '').toLowerCase()
  const allowed = name.endsWith('.docx') || name.endsWith('.pdf')
  if (!allowed) {
    message.error('仅支持 Word（.docx）和 PDF 文件')
    return false
  }
  if (file.size > 30 * 1024 * 1024) {
    message.error('文件过大，单份 SOP 请控制在 30MB 以内')
    return false
  }
  fileList.value = [file]
  result.value = null
  return false
}

function onRemove() {
  fileList.value = []
  result.value = null
}

async function handleParse() {
  const file = fileList.value[0]
  if (!file) {
    message.warning('请先选择 SOP 文件')
    return
  }
  parsing.value = true
  try {
    result.value = await parseDocument(file)
    message.success('上传完成，BGE-M3 双向量已入库')
  } catch {
    result.value = null
  } finally {
    parsing.value = false
  }
}
</script>

<template>
  <div>
    <PageHead
      kicker="知识库"
      title="文档解析"
      note="上传一份 SOP 后，系统会解析、切块，并直接做 BGE-M3 双向量入库。"
    >
      <a-button @click="router.push('/document')">文档列表</a-button>
    </PageHead>

    <div class="paper-panel parse-panel">
      <a-upload-dragger
        :file-list="fileList"
        :before-upload="beforeUpload"
        :max-count="1"
        accept=".docx,.pdf"
        @remove="onRemove"
      >
        <p class="ant-upload-drag-icon">
          <InboxOutlined />
        </p>
        <p class="ant-upload-text">点击或拖拽 SOP 文件到这里</p>
        <p class="ant-upload-hint">支持 .docx 和 .pdf，单份不超过 30MB。上传后会直接完成双向量入库。</p>
      </a-upload-dragger>
      <div class="parse-actions">
        <a-button type="primary" :loading="parsing" :disabled="!fileList.length" @click="handleParse">
          上传并入库
        </a-button>
      </div>
    </div>

    <a-spin :spinning="parsing">
      <template v-if="result">
        <div class="result-bar">
          <span>已保存为文档 #{{ result.id }}</span>
          <a-button type="primary" @click="router.push(`/document/${result.id}`)">查看详情</a-button>
        </div>
        <DocumentResultPanel :result="result" />
      </template>
    </a-spin>
  </div>
</template>

<style scoped>
.parse-panel {
  padding-bottom: 16px;
}

.parse-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.result-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 8px 0 12px;
}
</style>
