<script setup lang="ts">
import { computed } from 'vue';
import { TIME_KIND_LABEL, formatTimeOfDay, formatWeeks, groupSlots } from '../schedule';
import type { Entry } from '../types';

const props = defineProps<{ entry: Entry }>();

const segments = computed(() => groupSlots(props.entry.slots));
const timeKind = computed(() => props.entry.section.timeKind);
</script>

<template>
  <p v-if="timeKind !== 'FIXED'" class="ss-floating">
    <span class="ss-kind">{{ TIME_KIND_LABEL[timeKind] }}</span>
    <span class="ss-note">不进入课表网格，未完成自动时间冲突校验</span>
  </p>
  <p v-else-if="segments.length === 0" class="ss-floating">
    <span class="ss-note">本学期暂无有效课时</span>
  </p>
  <ul v-else class="ss-list">
    <li v-for="segment in segments" :key="segment.key" class="ss-item">
      <span class="ss-when">{{
        formatTimeOfDay(segment.weekday, segment.firstPeriod, segment.lastPeriod)
      }}</span>
      <span class="ss-weeks">{{ formatWeeks(segment.weeks) }}</span>
      <span class="ss-room">{{ segment.room }}</span>
      <span v-if="segment.changeId !== null" class="ss-changed">已变更</span>
    </li>
  </ul>
</template>

<style scoped>
.ss-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.ss-item {
  display: flex;
  flex-wrap: wrap;
  column-gap: 8px;
  font-variant-numeric: tabular-nums;
  line-height: 1.45;
}

.ss-when {
  font-weight: 600;
  color: var(--cms-text-primary);
}

.ss-weeks {
  color: var(--cms-text-secondary);
}

.ss-room {
  color: var(--cms-text-muted);
}

.ss-changed {
  padding: 0 4px;
  font-size: 11px;
  color: #92400e;
  background: #fef3c7;
  border-radius: 2px;
}

.ss-floating {
  margin: 0;
  display: flex;
  flex-wrap: wrap;
  column-gap: 8px;
  line-height: 1.45;
}

.ss-kind {
  font-weight: 600;
  color: #92400e;
}

.ss-note {
  color: var(--cms-text-muted);
  font-size: 12px;
}
</style>
