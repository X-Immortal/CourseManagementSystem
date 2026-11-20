<script setup lang="ts">
import { formatDateTime } from '../schedule';
import type { ActionFeedback, PendingVerification } from '../useEnrollmentWorkspace';

defineProps<{
  feedback: ActionFeedback | null;
  verifications: PendingVerification[];
  verifying: number | null;
}>();

const emit = defineEmits<{
  verify: [item: PendingVerification];
  dismiss: [];
  locate: [sectionId: number];
}>();

const TONE_LABEL: Record<ActionFeedback['tone'], string> = {
  success: '成功',
  error: '失败',
  warning: '待核对',
  info: '提示',
};
</script>

<template>
  <div class="as" aria-live="polite">
    <section
      v-for="item in verifications"
      :key="`v-${item.sectionId}`"
      class="as-row as-row--warning"
      :aria-label="`结果待核对：${item.label}`"
    >
      <span class="as-tag">结果待核对</span>
      <div class="as-body">
        <strong>{{ item.action === 'enroll' ? '选课' : '退课' }}：{{ item.label }}</strong>
        <span class="as-detail">
          {{ formatDateTime(item.submittedAt) }}
          提交后未收到明确回执。核对前已暂停对该班的再次提交，以免重复操作。
        </span>
      </div>
      <div class="as-actions">
        <el-button size="small" text @click="emit('locate', item.sectionId)">定位</el-button>
        <el-button
          size="small"
          type="primary"
          :loading="verifying === item.sectionId"
          @click="emit('verify', item)"
          >核对正式结果</el-button
        >
      </div>
    </section>

    <section v-if="feedback" class="as-row" :class="`as-row--${feedback.tone}`">
      <span class="as-tag">{{ TONE_LABEL[feedback.tone] }}</span>
      <div class="as-body">
        <strong>{{ feedback.title }}</strong>
        <span v-if="feedback.detail" class="as-detail">{{ feedback.detail }}</span>
      </div>
      <div class="as-actions">
        <el-button
          v-if="feedback.sectionId"
          size="small"
          text
          @click="emit('locate', feedback.sectionId)"
          >定位</el-button
        >
        <el-button size="small" text aria-label="关闭提示" @click="emit('dismiss')">关闭</el-button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.as {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.as:empty {
  display: none;
}

.as-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 8px 12px;
  border: 1px solid;
  border-left-width: 4px;
  border-radius: 4px;
  background: var(--cms-bg-surface);
}

.as-row--success {
  border-color: #bbf7d0;
  border-left-color: #15803d;
}

.as-row--error {
  border-color: #fecaca;
  border-left-color: #c53030;
}

.as-row--warning {
  border-color: #fde68a;
  border-left-color: #b45309;
  background: #fffdf5;
}

.as-row--info {
  border-color: #bfdbfe;
  border-left-color: var(--cms-primary);
}

.as-tag {
  flex-shrink: 0;
  padding: 1px 6px;
  font-size: 12px;
  font-weight: 600;
  border-radius: 2px;
  background: var(--cms-bg-subtle);
  color: var(--cms-text-secondary);
}

.as-row--success .as-tag {
  color: #166534;
  background: #dcfce7;
}

.as-row--error .as-tag {
  color: #991b1b;
  background: #fee2e2;
}

.as-row--warning .as-tag {
  color: #92400e;
  background: #fef3c7;
}

.as-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13px;
}

.as-detail {
  color: var(--cms-text-secondary);
  font-size: 12px;
}

.as-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}
</style>
