<script setup>
import zhCN from 'ant-design-vue/es/locale/zh_CN'
import { theme } from './theme'
</script>

<template>
  <a-config-provider :locale="zhCN" :theme="theme">
    <a-app>
      <router-view />
    </a-app>
  </a-config-provider>
</template>
