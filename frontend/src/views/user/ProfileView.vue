<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import PageHead from '../../components/PageHead.vue'
import { updateUser } from '../../api/user'
import { useUserStore } from '../../stores/user'
import { GENDER_OPTIONS } from '../../constants'
import { formatTime, isAdminRole, jobRoleText, roleText } from '../../utils/format'

const userStore = useUserStore()
const saving = ref(false)
const form = reactive({
  userAccount: '',
  userName: '',
  userAvatar: '',
  gender: undefined,
  newPassword: '',
  confirmPassword: '',
})

const displayName = computed(
  () => userStore.currentUser?.userName || userStore.currentUser?.userAccount || '未命名',
)

const admin = computed(() => isAdminRole(userStore.currentUser?.userRole))

function fill() {
  const user = userStore.currentUser || {}
  form.userAccount = user.userAccount || ''
  form.userName = user.userName || ''
  form.userAvatar = user.userAvatar || ''
  form.gender = user.gender
  form.newPassword = ''
  form.confirmPassword = ''
}

async function onSubmit() {
  if (form.newPassword || form.confirmPassword) {
    if (form.newPassword !== form.confirmPassword) {
      message.error('两次输入的密码不一致')
      return
    }
    if (form.newPassword.length < 8) {
      message.error('密码至少8个字符')
      return
    }
  }
  saving.value = true
  try {
    const payload = {
      id: userStore.currentUser.id,
      userAccount: form.userAccount.trim(),
      userName: form.userName.trim(),
      userAvatar: form.userAvatar.trim(),
      gender: form.gender,
    }
    if (form.newPassword) {
      payload.userPassword = form.newPassword
    }
    await updateUser(payload)
    await userStore.fetchCurrent(true)
    fill()
    message.success('个人信息更新成功')
  } finally {
    saving.value = false
  }
}

onMounted(fill)
</script>

<template>
  <div>
    <PageHead title="个人中心" note="修改个人资料和密码。" />
    <div class="profile-grid">
      <section class="profile-intro surface">
        <a-avatar :size="64" :src="form.userAvatar">{{ displayName.charAt(0) }}</a-avatar>
        <h2 class="profile-name">{{ displayName }}</h2>
        <p class="note">{{ roleText(userStore.currentUser?.userRole) }}</p>
        <p v-if="!admin" class="note">{{ jobRoleText(userStore.currentUser?.jobRole) }}</p>
        <p class="note">注册于 {{ formatTime(userStore.currentUser?.createTime) }}</p>
      </section>
      <a-form class="paper-panel" layout="vertical" :model="form" @finish="onSubmit">
        <a-form-item label="账号">
          <a-input :value="form.userAccount" disabled />
        </a-form-item>
        <a-form-item label="用户名" name="userName">
          <a-input v-model:value="form.userName" placeholder="请输入用户名" />
        </a-form-item>
        <a-form-item label="头像链接" name="userAvatar">
          <a-input v-model:value="form.userAvatar" placeholder="请输入头像URL" />
        </a-form-item>
        <a-form-item label="角色">
          <a-tag :color="admin ? 'blue' : 'green'">{{ roleText(userStore.currentUser?.userRole) }}</a-tag>
        </a-form-item>
        <a-form-item v-if="!admin" label="岗位">
          <a-tag>{{ jobRoleText(userStore.currentUser?.jobRole) }}</a-tag>
        </a-form-item>
        <a-form-item label="性别" name="gender">
          <a-select v-model:value="form.gender" allow-clear :options="GENDER_OPTIONS" placeholder="请选择性别" />
        </a-form-item>
        <a-divider>修改密码（选填）</a-divider>
        <a-form-item label="新密码" name="newPassword">
          <a-input-password v-model:value="form.newPassword" placeholder="不修改请留空" />
        </a-form-item>
        <a-form-item label="确认新密码" name="confirmPassword">
          <a-input-password v-model:value="form.confirmPassword" placeholder="请再次输入新密码" />
        </a-form-item>
        <a-button type="primary" html-type="submit" :loading="saving">保存</a-button>
      </a-form>
    </div>
  </div>
</template>

<style scoped>
.profile-grid { max-width: 1000px; }
.profile-intro {
  padding: 26px;
  background: linear-gradient(145deg,#dff3ef,#fff 85%);
  overflow-wrap: anywhere;
}
.profile-name {
  margin: 16px 0 0;
  font-size: 20px;
  font-weight: 600;
  line-height: 1.4;
}
</style>
