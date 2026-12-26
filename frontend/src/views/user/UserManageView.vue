<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message, Modal } from 'ant-design-vue'
import { Icon } from '@iconify/vue'
import plus from '@iconify-icons/ph/plus'
import PageHead from '../../components/PageHead.vue'
import RecordTable from '../../components/RecordTable.vue'
import dayjs from 'dayjs'
import { deleteUser, listUserByPage, updateUser } from '../../api/user'
import { isAdminRole, JOB_ROLE_OPTIONS, jobRoleText, roleText } from '../../utils/format'

const router = useRouter()
const loading = ref(false)
const userList = ref([])
const showEdit = ref(false)
const deleteLoading = reactive({})

const searchForm = reactive({
  userAccount: '',
  userName: '',
})

const editForm = reactive({
  id: '',
  userAccount: '',
  userName: '',
  userAvatar: '',
  userRole: 'user',
  jobRole: 'operator',
})

const pagination = reactive({
  current: 1,
  pageSize: 10,
  total: 0,
  showSizeChanger: true,
  pageSizeOptions: ['5', '10', '20', '50'],
  showTotal: (total) => `共 ${total} 条`,
})

const columns = [
  { title: 'ID', dataIndex: 'id', key: 'id', width: 80 },
  { title: '账号', dataIndex: 'userAccount', key: 'userAccount', width: 140 },
  { title: '用户名', dataIndex: 'userName', key: 'userName', width: 120 },
  { title: '头像', dataIndex: 'userAvatar', key: 'userAvatar', width: 80 },
  { title: '用户角色', dataIndex: 'userRole', key: 'userRole', width: 110 },
  { title: '岗位', dataIndex: 'jobRole', key: 'jobRole', width: 120 },
  { title: '创建时间', dataIndex: 'createTime', key: 'createTime', width: 180 },
  { title: '更新时间', dataIndex: 'updateTime', key: 'updateTime', width: 180 },
  { title: '操作', key: 'action', width: 140, fixed: 'right' },
]

async function fetchUserList() {
  loading.value = true
  try {
    const page = await listUserByPage({
      current: pagination.current,
      pageSize: pagination.pageSize,
      userAccount: searchForm.userAccount,
      userName: searchForm.userName,
    })
    userList.value = page?.records || []
    pagination.total = Number(page?.total || 0)
  } catch {
    userList.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.current = 1
  fetchUserList()
}

function handleReset() {
  searchForm.userAccount = ''
  searchForm.userName = ''
  pagination.current = 1
  fetchUserList()
}

function handleTableChange(pag) {
  pagination.current = pag.current
  pagination.pageSize = pag.pageSize
  fetchUserList()
}

function handleEdit(record) {
  editForm.id = record.id
  editForm.userAccount = record.userAccount
  editForm.userName = record.userName || ''
  editForm.userAvatar = record.userAvatar || ''
  editForm.userRole = isAdminRole(record.userRole) ? 'admin' : 'user'
  editForm.jobRole = record.jobRole || 'operator'
  showEdit.value = true
}

async function handleUpdateUser() {
  await updateUser({
    id: editForm.id,
    userName: editForm.userName,
    userAvatar: editForm.userAvatar,
    userRole: editForm.userRole,
    jobRole: editForm.userRole === 'admin' ? null : editForm.jobRole,
  })
  message.success('更新成功')
  showEdit.value = false
  fetchUserList()
}

function handleDelete(record) {
  Modal.confirm({
    title: '确认删除',
    content: `确认删除用户 "${record.userAccount}" 吗？删除后不可恢复`,
    okText: '确认',
    cancelText: '取消',
    async onOk() {
      deleteLoading[record.id] = true
      try {
        await deleteUser(record.id)
        message.success('删除成功')
        fetchUserList()
      } finally {
        deleteLoading[record.id] = false
      }
    },
  })
}

function formatDate(value) {
  if (value == null || value === '') return '—'
  const parsed = dayjs(value)
  return parsed.isValid() ? parsed.format('YYYY-MM-DD HH:mm:ss') : '—'
}

onMounted(fetchUserList)
</script>

<template>
  <div class="user-manage">
    <PageHead title="用户管理" note="管理账号、资料和角色。">
      <a-button type="primary" @click="router.push('/user/add')"><Icon :icon="plus" />添加用户</a-button>
    </PageHead>
    <div class="search-area">
      <a-form layout="inline" :model="searchForm" @finish="handleSearch">
        <a-form-item label="账号">
          <a-input v-model:value="searchForm.userAccount" placeholder="输入账号" allow-clear />
        </a-form-item>
        <a-form-item label="用户名">
          <a-input v-model:value="searchForm.userName" placeholder="输入用户名" allow-clear />
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit">搜索</a-button>
          <a-button style="margin-left: 8px" @click="handleReset">重置</a-button>
        </a-form-item>
      </a-form>
    </div>

    <RecordTable
      :columns="columns"
      :data-source="userList"
      :loading="loading"
      :pagination="pagination"
      :scroll="{ x: 1220 }"
      row-key="id"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'userAvatar'">
          <a-avatar :src="record.userAvatar" size="small">
            {{ record.userName?.charAt(0) || 'U' }}
          </a-avatar>
        </template>
        <template v-else-if="column.key === 'userRole'">
          <a-tag :color="isAdminRole(record.userRole) ? 'blue' : 'green'">
            {{ roleText(record.userRole) }}
          </a-tag>
        </template>
        <template v-else-if="column.key === 'jobRole'">
          {{ isAdminRole(record.userRole) ? '—' : jobRoleText(record.jobRole) }}
        </template>
        <template v-else-if="column.dataIndex === 'createTime'">
          {{ formatDate(record.createTime) }}
        </template>
        <template v-else-if="column.dataIndex === 'updateTime'">
          {{ formatDate(record.updateTime) }}
        </template>
        <template v-else-if="column.key === 'action'">
          <a-button type="link" size="small" @click="handleEdit(record)">编辑</a-button>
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
    </RecordTable>

    <a-modal v-model:open="showEdit" title="编辑用户" ok-text="保存" cancel-text="取消" @ok="handleUpdateUser">
      <a-form layout="vertical">
        <a-form-item label="账号">
          <a-input :value="editForm.userAccount" disabled />
        </a-form-item>
        <a-form-item label="用户名">
          <a-input v-model:value="editForm.userName" placeholder="请输入用户名" />
        </a-form-item>
        <a-form-item label="头像链接">
          <a-input v-model:value="editForm.userAvatar" placeholder="请输入头像URL" />
        </a-form-item>
        <a-form-item label="角色">
          <a-select v-model:value="editForm.userRole">
            <a-select-option value="user">普通用户</a-select-option>
            <a-select-option value="admin">管理员</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item v-if="editForm.userRole !== 'admin'" label="岗位">
          <a-select v-model:value="editForm.jobRole" :options="JOB_ROLE_OPTIONS" />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<style scoped>
.search-area {
  margin-bottom: 16px;
}
</style>
