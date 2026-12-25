<script setup>
defineProps({
  title: { type: String, required: true },
  note: { type: String, default: '' },
})
</script>

<template>
  <header class="page-head">
    <div>
      <h2>{{ title }}</h2>
      <p v-if="note" class="note">{{ note }}</p>
    </div>
    <div class="page-head-extra">
      <slot />
    </div>
  </header>
</template>
