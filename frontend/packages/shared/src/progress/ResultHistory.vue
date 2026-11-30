<script setup lang="ts">
import { ElButton } from 'element-plus';
import { computed } from 'vue';
import { usePortal } from '../workspace/usePortal';
import { progressApi } from './api';
import { useProgressQuery } from './state';
import { gradeText } from './types';
const props = defineProps<{ role: 'admin' | 'student'; id: number }>();
const api = progressApi(usePortal().api);
const { data, error, loading, reload } = useProgressQuery(
  computed(() => props.id),
  (id) => api.history(props.role, id),
);
</script>
<template>
  <p v-if="loading">正在读取更正记录…</p>
  <p v-else-if="error" role="alert">{{ error }} <el-button @click="reload">重试</el-button></p>
  <p v-else-if="!data?.length">暂无更正记录。</p>
  <article v-for="change in data" :key="change.id">
    <strong
      >{{ change.correctedName }} · {{ new Date(change.correctedAt).toLocaleString() }}</strong
    >
    <p>
      更正前 {{ gradeText(change.beforeScore, change.beforeGrade, change.beforePassed) }} ·
      {{ change.beforeCredits ?? '—' }} 学分 · {{ change.beforeVersion }}
      {{ change.beforeCategory || '归属待定' }} · {{ change.beforeRule }} {{ change.beforePending }}
    </p>
    <p>
      更正后 {{ gradeText(change.afterScore, change.afterGrade, change.afterPassed) }} ·
      {{ change.afterCredits ?? '—' }} 学分 · {{ change.afterVersion }}
      {{ change.afterCategory || '归属待定' }} · {{ change.afterRule }} {{ change.afterPending }}
    </p>
    <p>依据 {{ change.reason }}</p>
  </article>
</template>
