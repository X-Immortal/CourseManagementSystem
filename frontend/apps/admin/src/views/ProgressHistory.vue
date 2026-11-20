<script setup lang="ts">
import { ref, watch } from 'vue';
import { toApiClientError, type PortalAuthModule, type CorrectionLogItem } from '@cms/shared';
const props = defineProps<{ resultId?: number; authModule: PortalAuthModule }>();
const visible = defineModel<boolean>({ required: true });
const logs = ref<CorrectionLogItem[]>([]),
  error = ref(''),
  busy = ref(false);
watch(visible, async (show) => {
  if (!show || !props.resultId) return;
  busy.value = true;
  error.value = '';
  logs.value = [];
  try {
    logs.value = (
      await props.authModule.apiClient.get<CorrectionLogItem[]>(
        '/admin/progress/results/' + props.resultId + '/corrections',
      )
    ).data;
  } catch (e) {
    error.value = toApiClientError(e).message;
  } finally {
    busy.value = false;
  }
});
</script>
<template>
  <el-dialog v-model="visible" title="更正记录" width="min(640px,96vw)"
    ><el-alert v-if="error" type="error" :title="error" />
    <p v-if="busy">读取中…</p>
    <article v-for="l in logs" :key="l.id">
      <b>{{ l.reason }}</b>
      <p>
        成绩 {{ l.prevScore ?? '—' }} → {{ l.newScore ?? '—' }} · 认定学分
        {{ l.prevRecognizedCredits ?? '—' }} → {{ l.newRecognizedCredits ?? '—' }}
      </p>
      <p>{{ l.prevCategoryPath }} → {{ l.newCategoryPath }} · {{ l.newRecognitionRule }}</p>
      <small
        >{{ l.correctedByName }} ·
        {{ l.correctedAt && new Date(l.correctedAt).toLocaleString('zh-CN') }}</small
      >
    </article>
    <el-empty v-if="!busy && !error && !logs.length" description="这条修读记录没有更正历史"
  /></el-dialog>
</template>
