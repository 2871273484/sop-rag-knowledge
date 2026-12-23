<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import AuthShell from '../../components/AuthShell.vue'
import { register } from '../../api/user'

const router = useRouter()
const loading = ref(false)
const form = reactive({
  userAccount: '',
  userPassword: '',
  checkPassword: '',
})

async function onSubmit() {
  if (form.userPassword !== form.checkPassword) {
    message.warning('两次输入的密码不一致')
    return
  }
  loading.value = true
  try {
    await register({
      userAccount: form.userAccount.trim(),
      userPassword: form.userPassword,
      checkPassword: form.checkPassword,
    })
    message.success('注册成功')
    router.push('/login')
  } catch {
    // 错误文案由请求层弹出
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <AuthShell title="注册" desc="账号至少 4 位，密码至少 8 位">
    <a-form layout="vertical" :model="form" @finish="onSubmit">
      <a-form-item
        label="账号"
        name="userAccount"
        :rules="[{ required: true, min: 4, message: '账号至少 4 位' }]"
      >
        <a-input v-model:value="form.userAccount" autocomplete="username" placeholder="请输入账号" />
      </a-form-item>
      <a-form-item
        label="密码"
        name="userPassword"
        :rules="[{ required: true, min: 8, message: '密码至少 8 位' }]"
      >
        <a-input-password
          v-model:value="form.userPassword"
          autocomplete="new-password"
          placeholder="请输入密码"
        />
      </a-form-item>
      <a-form-item
        label="再输一次"
        name="checkPassword"
        :rules="[{ required: true, min: 8, message: '再写一遍密码' }]"
      >
        <a-input-password
          v-model:value="form.checkPassword"
          autocomplete="new-password"
          placeholder="请再次输入密码"
        />
      </a-form-item>
      <a-button type="primary" html-type="submit" block :loading="loading">注册</a-button>
    </a-form>
    <p class="switch">
      <router-link to="/login">已有账号？去登录</router-link>
    </p>
  </AuthShell>
</template>
