<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { addUser } from '../../api/user'
import PageHead from '../../components/PageHead.vue'
import { JOB_ROLE_OPTIONS } from '../../utils/format'

const router = useRouter()
const formRef = ref()
const loading = ref(false)

const userForm = reactive({
  userAccount: '',
  userName: '',
  userRole: 'user',
  jobRole: 'operator',
})

const rules = {
  userAccount: [
    { required: true, message: '请输入账号' },
    { min: 4, message: '账号长度至少4位' },
  ],
  userRole: [{ required: true, message: '请选择角色' }],
  jobRole: [{ required: true, message: '请选择岗位' }],
}

async function handleSubmit() {
  loading.value = true
  try {
    await addUser({
      ...userForm,
      jobRole: userForm.userRole === 'admin' ? null : userForm.jobRole,
      userPassword: '12345678',
    })
    message.success('添加成功')
    router.push('/user')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div>
    <PageHead title="添加用户" note="填写账号，分配角色。">
      <a-button @click="router.push('/user')">返回列表</a-button>
    </PageHead>
    <div class="form-card paper-panel">
      <a-form
        ref="formRef"
        :model="userForm"
        :rules="rules"
        layout="vertical"
        @finish="handleSubmit"
      >
        <a-form-item label="用户账号" name="userAccount">
          <a-input v-model:value="userForm.userAccount" placeholder="请输入账号（至少4位）" />
        </a-form-item>
        <a-form-item label="用户昵称" name="userName">
          <a-input v-model:value="userForm.userName" placeholder="请输入昵称" />
        </a-form-item>
        <a-form-item label="用户角色" name="userRole">
          <a-select v-model:value="userForm.userRole" placeholder="请选择角色">
            <a-select-option value="user">普通用户</a-select-option>
            <a-select-option value="admin">管理员</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item v-if="userForm.userRole !== 'admin'" label="岗位" name="jobRole">
          <a-select v-model:value="userForm.jobRole" :options="JOB_ROLE_OPTIONS" placeholder="请选择岗位" />
        </a-form-item>
        <a-form-item>
          <a-alert message="默认密码为 12345678" type="info" show-icon style="margin-bottom: 16px" />
          <a-space>
            <a-button type="primary" html-type="submit" :loading="loading">提交</a-button>
            <a-button @click="router.back()">取消</a-button>
          </a-space>
        </a-form-item>
      </a-form>
    </div>
  </div>
</template>

<style scoped>
.form-card {
  max-width: 640px;
  padding: clamp(18px, 2vw, 32px);
}
.form-card :deep(.ant-form-item:last-child) { margin-bottom: 0; }
</style>
