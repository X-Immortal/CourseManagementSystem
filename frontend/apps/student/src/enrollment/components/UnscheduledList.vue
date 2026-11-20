<script setup lang="ts">
import { computed } from 'vue';
import { SOURCE_LABEL, TIME_KIND_LABEL } from '../schedule';
import type { Entry } from '../types';

const props = defineProps<{ enrolled: Entry[]; candidate?: Entry | null }>();

const rows = computed(() => {
  const list = props.enrolled
    .filter((entry) => entry.section.timeKind !== 'FIXED')
    .map((entry) => ({ entry, preview: false }));
  const candidate = props.candidate;
  if (candidate && candidate.section.source === null && candidate.section.timeKind !== 'FIXED') {
    list.push({ entry: candidate, preview: true });
  }
  return list;
});
</script>

<template>
  <section class="ul" aria-label="自由时间与时间待确认课程">
    <h3 class="ul-title">
      自由时间 / 时间待确认
      <span class="ul-hint">不进入网格，未完成自动时间冲突校验</span>
    </h3>
    <p v-if="rows.length === 0" class="ul-empty">暂无此类课程。</p>
    <ul v-else class="ul-list">
      <li
        v-for="row in rows"
        :key="row.entry.section.id"
        class="ul-item"
        :class="{ 'ul-item--preview': row.preview }"
      >
        <span class="ul-kind">{{ TIME_KIND_LABEL[row.entry.section.timeKind] }}</span>
        <span class="ul-name"
          >《{{ row.entry.section.name }}》{{ row.entry.section.classCode }} 班</span
        >
        <span class="ul-meta"
          >{{ row.entry.section.campus }} · {{ row.entry.section.teacher }}</span
        >
        <span v-if="row.preview" class="ul-flag ul-flag--preview">预览中（未占名额）</span>
        <span v-else-if="row.entry.section.source" class="ul-flag">{{
          SOURCE_LABEL[row.entry.section.source]
        }}</span>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.ul {
  padding: 10px 12px;
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  background: var(--cms-bg-subtle);
}

.ul-title {
  margin: 0 0 6px;
  font-size: 13px;
  font-weight: 600;
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px;
}

.ul-hint {
  font-size: 12px;
  font-weight: 400;
  color: var(--cms-text-muted);
}

.ul-empty {
  margin: 0;
  font-size: 12px;
  color: var(--cms-text-muted);
}

.ul-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.ul-item {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 10px;
  padding: 5px 8px;
  font-size: 13px;
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 3px;
}

.ul-item--preview {
  border: 1.5px dashed var(--cms-primary);
}

.ul-kind {
  font-size: 12px;
  font-weight: 600;
  color: #92400e;
}

.ul-name {
  font-weight: 600;
}

.ul-meta {
  font-size: 12px;
  color: var(--cms-text-muted);
}

.ul-flag {
  margin-left: auto;
  font-size: 12px;
  color: var(--cms-text-secondary);
}

.ul-flag--preview {
  color: var(--cms-primary);
  font-weight: 600;
}
</style>
