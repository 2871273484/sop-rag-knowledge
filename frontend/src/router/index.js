import { createRouter, createWebHistory } from 'vue-router'
import { message } from 'ant-design-vue'
import { useUserStore } from '../stores/user'
import BasicLayout from '../layouts/BasicLayout.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      component: () => import('../views/user/LoginView.vue'),
      meta: { public: true, title: '登录' },
    },
    {
      path: '/register',
      component: () => import('../views/user/LoginView.vue'),
      meta: { public: true, title: '注册' },
    },
    {
      path: '/',
      component: BasicLayout,
      children: [
        {
          path: '',
          component: () => import('../views/HomeView.vue'),
          meta: { title: '首页' },
        },
        {
          path: 'user',
          component: () => import('../views/user/UserManageView.vue'),
          meta: { title: '用户管理', admin: true },
        },
        {
          path: 'user/add',
          component: () => import('../views/user/AddUser.vue'),
          meta: { title: '添加用户', admin: true },
        },
        {
          path: 'profile',
          component: () => import('../views/user/ProfileView.vue'),
          meta: { title: '个人中心' },
        },
        {
          path: 'retrieve',
          component: () => import('../views/retrieve/RetrieveView.vue'),
          meta: { title: '混合检索' },
        },
        {
          path: 'chat',
          component: () => import('../views/chat/ChatView.vue'),
          meta: { title: 'SOP 问答' },
        },
        {
          path: 'faq',
          component: () => import('../views/faq/FaqManageView.vue'),
          meta: { title: 'FAQ 管理', admin: true },
        },
        {
          path: 'eval',
          component: () => import('../views/eval/EvalView.vue'),
          meta: { title: '评测集', admin: true },
        },
        {
          path: 'document',
          component: () => import('../views/document/DocumentListView.vue'),
          meta: { title: '文档列表', admin: true },
        },
        {
          path: 'document/parse',
          component: () => import('../views/document/DocumentParseView.vue'),
          meta: { title: '文档解析', admin: true },
        },
        {
          path: 'document/update',
          component: () => import('../views/document/DocumentUpdateView.vue'),
          meta: { title: '文档更新', admin: true },
        },
        {
          path: 'document/:id',
          component: () => import('../views/document/DocumentDetailView.vue'),
          meta: { title: '文档详情', admin: true },
        },
        {
          path: 'admin/user',
          redirect: '/user',
        },
      ],
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
})

router.beforeEach(async (to) => {
  const store = useUserStore()
  await store.fetchCurrent()
  if (!store.isLogin && !to.meta.public) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (store.isLogin && to.meta.public) {
    return { path: '/' }
  }
  if (to.meta.admin && !store.isAdmin) {
    message.warning('没有管理员权限')
    return { path: '/' }
  }
  return true
})

router.afterEach((to) => {
  document.title = `${to.meta.title || 'SOP 知识库'} · Positive`
  window.scrollTo(0, 0)
})

export default router
