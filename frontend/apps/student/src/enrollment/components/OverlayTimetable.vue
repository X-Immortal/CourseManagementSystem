<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import TimetableGrid from './TimetableGrid.vue';
import UnscheduledList from './UnscheduledList.vue';
import WeekStepper from './WeekStepper.vue';
import { buildSemesterBlocks, buildWeekBlocks } from '../blocks';
import type { Entry, Notice } from '../types';

const props = withDefaults(
  defineProps<{
    enrolled: Entry[];
    candidate?: Entry | null;
    notices?: Notice[];
    weekCount: number;
    currentWeek: number;
    interactive?: boolean;
    dense?: boolean;
  }>(),
  { candidate: null, notices: () => [], interactive: false, dense: false },
);

const emit = defineEmits<{ select: [sectionId: number] }>();

const mode = ref<'semester' | 'week'>('semester');
const week = ref(props.currentWeek);

watch(
  () => props.currentWeek,
  (value) => {
    week.value = value;
  },
);

const conflictWeeks = computed(() => {
  const weeks = new Set<number>();
  for (const overlap of props.candidate?.check.conflicts ?? []) {
    for (const item of overlap.weeks) weeks.add(item);
  }
  return [...weeks].sort((a, b) => a - b);
});

const blocks = computed(() => {
  const options = {
    enrolled: props.enrolled,
    candidate: props.candidate,
    focusedSectionId: props.candidate?.section.id ?? null,
  };
  return mode.value === 'semester'
    ? buildSemesterBlocks(options)
    : buildWeekBlocks({ ...options, week: week.value, notices: props.notices });
});

const caption = computed(() => {
  const scope = mode.value === 'semester' ? '学期整体课表' : `第 ${week.value} 周课表`;
  return props.candidate && props.candidate.section.source === null
    ? `${scope}，叠加预览《${props.candidate.section.name}》${props.candidate.section.classCode} 班`
    : scope;
});

function jumpToConflict(): void {
  const first = conflictWeeks.value.find((item) => item >= week.value) ?? conflictWeeks.value[0];
  if (first !== undefined) {
    mode.value = 'week';
    week.value = first;
  }
}
</script>

<template>
  <section class="ot" aria-label="正式课表与候选叠加预览">
    <div class="ot-toolbar">
      <el-radio-group v-model="mode" size="small" aria-label="课表范围">
        <el-radio-button value="semester">学期整体</el-radio-button>
        <el-radio-button value="week">按周</el-radio-button>
      </el-radio-group>
      <WeekStepper
        v-if="mode === 'week'"
        v-model="week"
        :week-count="weekCount"
        :current-week="currentWeek"
      />
      <el-button
        v-if="conflictWeeks.length && !(mode === 'week' && conflictWeeks.includes(week))"
        size="small"
        type="danger"
        plain
        @click="jumpToConflict"
        >查看冲突周（第 {{ conflictWeeks[0] }} 周起）</el-button
      >
    </div>

    <ul class="ot-legend" aria-label="图例">
      <li><i class="lg lg-self" />自选</li>
      <li><i class="lg lg-assigned" />指选</li>
      <li><i class="lg lg-preview" />预览中（未占名额）</li>
      <li><i class="lg lg-conflict" />确定冲突</li>
      <li v-if="mode === 'week'"><i class="lg lg-cancel" />停课 / 已调出</li>
    </ul>

    <TimetableGrid
      :blocks="blocks"
      :caption="caption"
      :interactive="interactive"
      :dense="dense"
      @select="emit('select', $event)"
    />

    <UnscheduledList :enrolled="enrolled" :candidate="candidate" />
  </section>
</template>

<style scoped>
.ot {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ot-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.ot-legend {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 12px;
  color: var(--cms-text-secondary);
}

.ot-legend li {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.lg {
  display: inline-block;
  width: 14px;
  height: 10px;
  border-radius: 2px;
  border: 1px solid;
}

.lg-self {
  background: #eef4ff;
  border-color: #2f5bd3;
}

.lg-assigned {
  background: #f1effa;
  border-color: #5b4bb7;
}

.lg-preview {
  background: #ffffff;
  border: 1.5px dashed var(--cms-primary);
}

.lg-conflict {
  background: #fdf0f0;
  border-color: #c53030;
}

.lg-cancel {
  background: #eceff3;
  border: 1px dashed #8a94a3;
}
</style>
