<script setup>
defineProps({
  title: { type: String, required: true },
  desc: { type: String, default: '' },
})
</script>

<template>
  <div class="auth-page">
    <section class="auth-card">
      <h1>{{ title }}</h1>
      <p v-if="desc" class="auth-desc">{{ desc }}</p>
      <slot />
    </section>
  </div>
</template>
