<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { getDocument, vectorizeDocument } from '../../api/document'
import DocumentResultPanel from '../../components/DocumentResultPanel.vue'
import PageHead from '../../components/PageHead.vue'
import { formatTime } from '../../utils/format'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const router = useRouter()
const user = useUserStore()
const loading = ref(false)
const vectorizing = ref(false)
const result = ref(null)

async function fetchDetail() {
  const id = Number(route.params.id)
  if (!id) {
    message.error('文档编号无效')
    router.replace('/document')
    return
  }
  loading.value = true
  try {
    result.value = await getDocument(id)
  } catch {
    result.value = null
  } finally {
    loading.value = false
  }
}

async function handleVectorize() {
  if (!result.value?.id) return
  vectorizing.value = true
  try {
    await vectorizeDocument(result.value.id)
    message.success('双向量入库完成')
    await fetchDetail()
  } finally {
    vectorizing.value = false
  }
}

onMounted(fetchDetail)
watch(() => route.params.id, fetchDetail)
</script>

<template>
  <div>
    <PageHead
      title="文档详情"
      :note="result ? `${result.metadata?.documentCode || result.fileName} · 解析于 ${formatTime(result.createTime)}` : '查看解析后的标题、条款和参数表。'"
    >
      <a-button @click="router.push('/document')">返回列表</a-button>
      <a-button
        v-if="user.isAdmin && result && (result.vectorStatus === 'failed' || result.vectorStatus === 'pending')"
        :loading="vectorizing"
        @click="handleVectorize"
      >
        重试入库
      </a-button>
      <a-button v-if="user.isAdmin" type="primary" @click="router.push('/document/parse')">继续上传</a-button>
    </PageHead>

    <a-spin :spinning="loading">
      <a-empty v-if="!loading && !result" description="这份文档不存在，或你没有查看权限。" />
      <DocumentResultPanel v-else-if="result" :result="result" />
    </a-spin>
  </div>
</template>
