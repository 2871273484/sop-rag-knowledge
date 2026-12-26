<script setup>
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { Icon } from '@iconify/vue'
import lock from '@iconify-icons/ph/lock-simple'
import person from '@iconify-icons/ph/user'
import arrow from '@iconify-icons/ph/arrow-right'
import { register } from '../../api/user'
import { useUserStore } from '../../stores/user'
import { JOB_ROLE_OPTIONS } from '../../utils/format'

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
  jobRole: 'operator',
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
  jobRole: [
    { required: !isLogin.value, message: '请选择岗位', trigger: 'change' },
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
        jobRole: formState.jobRole,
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
    <div class="seaside">
      <div class="brand"><img src="/positive.svg" width="42" alt="" />Positive</div>
      <h2>SOP 知识库</h2>
    </div>
    <div class="login-box">
      <div class="login-header">
        <h1>{{ isLogin ? '欢迎回来' : '创建账号' }}</h1>
        <p>{{ isLogin ? '登录后，继续上次的对话。' : '注册后就能查 SOP。' }}</p>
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
            autocomplete="username"
          >
            <template #prefix><Icon :icon="person" /></template>
          </a-input>
        </a-form-item>

        <a-form-item name="userPassword" label="密码">
          <a-input-password
            v-model:value="formState.userPassword"
            placeholder="请输入密码"
            size="large"
            :autocomplete="isLogin ? 'current-password' : 'new-password'"
          >
            <template #prefix><Icon :icon="lock" /></template>
          </a-input-password>
        </a-form-item>

        <a-form-item v-if="!isLogin" name="jobRole" label="岗位">
          <a-select
            v-model:value="formState.jobRole"
            :options="JOB_ROLE_OPTIONS"
            placeholder="请选择岗位"
            size="large"
          />
        </a-form-item>

        <a-form-item v-if="!isLogin" name="checkPassword" label="确认密码">
          <a-input-password
            v-model:value="formState.checkPassword"
            placeholder="请再次输入密码"
            size="large"
            autocomplete="new-password"
          >
            <template #prefix><Icon :icon="lock" /></template>
          </a-input-password>
        </a-form-item>

        <a-form-item>
          <a-button type="primary" html-type="submit" :loading="loading" size="large" block>
            {{ isLogin ? '登录' : '注册' }} <Icon v-if="!loading" :icon="arrow" />
          </a-button>
        </a-form-item>
      </a-form>

      <div class="login-footer">
        {{ isLogin ? '还没有账号？' : '已有账号？' }}
        <button :disabled="loading" @click="toggleMode">{{ isLogin ? '立即注册' : '立即登录' }}</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.login-container {
  min-height: 100dvh;
  display: grid;
  grid-template-columns: 1.25fr minmax(450px, 1fr);
  align-items: center;
  background: linear-gradient(110deg,#eef6f2,#fff 88%);
  padding: 20px;
}
.seaside {
  align-self: stretch;
  border-radius: 24px;
  padding: 5vw;
  background: linear-gradient(140deg,#f4fbf8e6,transparent 53%), url('../../assets/positive-seaside.webp') 72% 55% / cover;
}
.seaside h2 { color: #163f3c; font-size: clamp(28px, 3vw, 48px); margin: 24px 0; letter-spacing: -.03em; }
.brand { font-size: 29px; }

.login-box {
  width: min(76%, 380px);
  margin: 32px auto;
}
.login-box :deep(.ant-input-prefix) { color: var(--muted); margin-right: 10px; font-size: 20px; }
.login-header { margin-bottom: 30px; }

.login-header h1 {
  margin: 0 0 8px;
  color: var(--ink);
  font-size: 32px;
  font-weight: 700;
}

.login-header p {
  margin: 0;
  color: var(--muted);
  font-size: 15px;
}

.login-footer {
  margin-top: 4px;
  color: var(--muted);
}

.login-footer button {
  color: var(--teal);
  background: none;
  border: 0;
  font-weight: 600;
}
.login-footer button:hover { text-decoration: underline; }
@media (max-width: 820px) {
  .login-container { display: block; padding: 12px; }
  .seaside { height: clamp(150px, 27vh, 240px); background-position: 80% 52%; }
  .brand { font-size: 23px; }
  .seaside h2 { margin-top: 10px; font-size: 24px; }
  .login-box { width: min(90%,420px); }
  .login-header { margin-bottom: 20px; }
  .login-header h1 { font-size: 26px; }
}
</style>
