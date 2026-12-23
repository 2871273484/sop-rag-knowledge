<script setup>
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { LockOutlined, UserOutlined } from '@ant-design/icons-vue'
import { register } from '../../api/user'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const formRef = ref()
const loading = ref(false)
const isLogin = ref(route.path !== '/register')

const formState = reactive({
  userAccount: '',
  userPassword: '',
  checkPassword: '',
})

const validateCheckPassword = async (_rule, value) => {
  if (!isLogin.value && value !== formState.userPassword) {
    return Promise.reject('两次输入的密码不一致')
  }
  return Promise.resolve()
}

const rules = computed(() => ({
  userAccount: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    { min: 4, message: '账号至少4个字符', trigger: 'blur' },
  ],
  userPassword: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 8, message: '密码至少8个字符', trigger: 'blur' },
  ],
  checkPassword: [
    { required: !isLogin.value, message: '请确认密码', trigger: 'blur' },
    { validator: validateCheckPassword, trigger: 'blur' },
  ],
}))

function toggleMode() {
  isLogin.value = !isLogin.value
  formRef.value?.resetFields()
}

async function handleSubmit() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  loading.value = true
  try {
    if (isLogin.value) {
      await userStore.login({
        userAccount: formState.userAccount.trim(),
        userPassword: formState.userPassword,
      })
      message.success('登录成功')
      const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
      router.push(redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/')
    } else {
      const id = await register({
        userAccount: formState.userAccount.trim(),
        userPassword: formState.userPassword,
        checkPassword: formState.checkPassword,
      })
      message.success(id != null ? `注册成功，用户ID：${id}` : '注册成功')
      isLogin.value = true
      formRef.value?.resetFields()
    }
  } catch {
    // 错误文案由请求层弹出
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-container">
    <div class="login-box">
      <div class="login-header">
        <h1>Positive</h1>
        <p>{{ isLogin ? '欢迎回来' : '创建账号' }}</p>
      </div>

      <a-form
        ref="formRef"
        :model="formState"
        :rules="rules"
        layout="vertical"
        @finish="handleSubmit"
      >
        <a-form-item name="userAccount" label="账号">
          <a-input
            v-model:value="formState.userAccount"
            placeholder="请输入账号"
            size="large"
            autocomplete="off"
            @pressEnter="handleSubmit"
          >
            <template #prefix><UserOutlined /></template>
          </a-input>
        </a-form-item>

        <a-form-item name="userPassword" label="密码">
          <a-input-password
            v-model:value="formState.userPassword"
            placeholder="请输入密码"
            size="large"
            autocomplete="new-password"
            @pressEnter="handleSubmit"
          >
            <template #prefix><LockOutlined /></template>
          </a-input-password>
        </a-form-item>

        <a-form-item v-if="!isLogin" name="checkPassword" label="确认密码">
          <a-input-password
            v-model:value="formState.checkPassword"
            placeholder="请再次输入密码"
            size="large"
            autocomplete="new-password"
          >
            <template #prefix><LockOutlined /></template>
          </a-input-password>
        </a-form-item>

        <a-form-item>
          <a-button type="primary" html-type="submit" :loading="loading" size="large" block>
            {{ isLogin ? '登录' : '注册' }}
          </a-button>
        </a-form-item>
      </a-form>

      <div class="login-footer">
        <span v-if="isLogin">
          还没有账号？<a @click="toggleMode">立即注册</a>
        </span>
        <span v-else>
          已有账号？<a @click="toggleMode">立即登录</a>
        </span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.login-container {
  width: 100%;
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f0f2f5;
}

.login-box {
  width: 400px;
  max-width: calc(100% - 32px);
  padding: 40px;
  background: #fff;
  border-radius: 16px;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.08);
}

.login-header {
  text-align: center;
  margin-bottom: 30px;
}

.login-header h1 {
  margin: 0 0 8px;
  color: #1677ff;
  font-size: 28px;
  font-weight: 700;
}

.login-header p {
  margin: 0;
  color: #666;
  font-size: 14px;
}

.login-footer {
  text-align: center;
  margin-top: 4px;
  color: #666;
}

.login-footer a {
  color: #1677ff;
  cursor: pointer;
}

.login-footer a:hover {
  text-decoration: underline;
}
</style>
