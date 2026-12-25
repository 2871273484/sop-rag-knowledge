<script setup>
import { computed } from 'vue'

const props = defineProps({ columns: { type: Array, required: true } })
const labeled = computed(() => props.columns.map(column => ({
  ...column,
  customCell: (...args) => ({
    ...column.customCell?.(...args),
    'data-field': column.title,
  }),
})))
</script>

<template>
  <a-table class="records" :columns="labeled">
    <template #bodyCell="cell"><slot name="bodyCell" v-bind="cell" /></template>
  </a-table>
</template>

<style>
@media (max-width: 760px) {
  .records .ant-table-content table { width: 100% !important; }
  .records colgroup, .records thead, .records .ant-table-measure-row { display: none; }
  .records table, .records tbody, .records tr.ant-table-row { display: block; }
  .records .ant-table-row { padding: 12px 16px; border-bottom: 1px solid var(--line); }
  .content .records .ant-table-tbody > tr > td[data-field] {
    display: block;
    position: relative !important;
    padding: 6px 0 6px 98px;
    min-height: 34px;
    border: 0;
    white-space: normal;
  }
  .records td[data-field]::before {
    content: attr(data-field);
    position: absolute;
    left: 0;
    top: 7px;
    width: 92px;
    font-size: 13px;
    color: var(--muted);
  }
  .records td[data-field]::after { display: none; }
  .records td[data-field="操作"]::before { top: 14px; }
  .records .ant-table-row .answer-cell, .records .ant-table-row .snippet-cell { display: block; }
}
</style>
