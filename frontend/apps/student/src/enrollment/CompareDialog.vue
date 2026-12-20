<script setup lang="ts">
import { ElButton, ElCheckbox, ElTag } from 'element-plus';
import { computed, ref } from 'vue';
import { buildScheduleDays } from './schedule';
import {
  PERIOD_TIMES,
  days,
  reasonLabel,
  scheduleOf,
  sourceLabel,
  timeLabelOf,
  weeksLabel,
  type Entry,
} from './types';

const props = defineProps<{
  entries: Entry[];
  official: Entry[];
  termName?: string;
  disabled?: boolean;
}>();

const emit = defineEmits<{
  remove: [sectionId: number];
  detail: [sectionId: number];
  action: [sectionId: number];
}>();

const viewMode = ref<'matrix' | 'grid'>('matrix');
const onlyDiff = ref(false);

interface CompareRow {
  key: string;
  label: string;
  values: { text: string; tone?: 'ok' | 'warn' | 'danger' | 'muted' }[];
  hasDiff: boolean;
}

function blocksOf(entry: Entry) {
  return entry.section.source ? entry.check.dropBlocks : entry.check.addBlocks;
}

function attributionText(entry: Entry) {
  if (!entry.attributions?.length) return '未匹配当前培养方案';
  return entry.attributions
    .map((a) => {
      const credits = a.recognizedCredits !== null ? `（认定 ${a.recognizedCredits} 学分）` : '';
      const cond = !a.countsTowardTotal ? '·仅满足条件' : '';
      return `${a.categoryPath}${credits}${cond}`;
    })
    .join('；');
}

function conflictSummary(entry: Entry): { text: string; tone: 'ok' | 'warn' | 'danger' } {
  const conflicts = entry.check.schedule.filter((a) => a.kind === 'CONFLICT');
  if (conflicts.length) {
    const first = conflicts[0]!;
    return {
      text: `冲突：${first.name}（${timeLabelOf(first.weekday, first.firstPeriod, first.lastPeriod)}）${
        conflicts.length > 1 ? ` 等 ${conflicts.length} 处` : ''
      }`,
      tone: 'danger',
    };
  }
  const cross = entry.check.schedule.filter((a) => a.kind === 'CAMPUS_TRANSFER');
  if (cross.length) {
    return { text: `相邻跨校区提醒（${cross[0]!.name}）`, tone: 'warn' };
  }
  if (entry.section.timeKind !== 'FIXED') {
    return { text: '无固定时间，需自行核对', tone: 'warn' };
  }
  return { text: '与正式课表无时间冲突', tone: 'ok' };
}

function priorText(entry: Entry) {
  if (!entry.priorStudies?.length) return '无既往修读记录';
  return entry.priorStudies
    .map((p) => `${p.termName}${p.passed ? '已通过（重复修读不计总学分）' : '未通过'}`)
    .join('；');
}

function blocksText(entry: Entry): { text: string; tone: 'ok' | 'danger' } {
  const list = blocksOf(entry);
  if (!list.length) return { text: entry.section.source ? '当前可退选' : '当前可补选', tone: 'ok' };
  return {
    text: list.map((b) => `${reasonLabel[b.kind]}：${b.message}`).join('；'),
    tone: 'danger',
  };
}

const rows = computed<CompareRow[]>(() => {
  const list = props.entries;
  const defs: {
    key: string;
    label: string;
    value: (e: Entry) => { text: string; tone?: 'ok' | 'warn' | 'danger' | 'muted' };
  }[] = [
    {
      key: 'code',
      label: '课号 / 班号',
      value: (e) => ({ text: `${e.section.code} · ${e.section.classCode}班` }),
    },
    {
      key: 'teacher',
      label: '任课教师',
      value: (e) => ({ text: e.section.teacher || '待定' }),
    },
    {
      key: 'campus',
      label: '开课校区',
      value: (e) => ({ text: e.section.campus || '未标注' }),
    },
    {
      key: 'credits',
      label: '学分 / 类别',
      value: (e) => ({ text: `${e.section.credits} 学分 · ${e.section.category}` }),
    },
    {
      key: 'schedule',
      label: '上课安排',
      value: (e) => ({ text: scheduleOf(e) }),
    },
    {
      key: 'conflict',
      label: '时间冲突校验',
      value: (e) => conflictSummary(e),
    },
    {
      key: 'seats',
      label: '名额余量',
      value: (e) => {
        const left = e.section.capacity - e.section.occupied;
        return {
          text: `余 ${left} / ${e.section.capacity}（已选 ${e.section.occupied}）`,
          tone: left <= 0 ? 'danger' : left <= 5 ? 'warn' : 'ok',
        };
      },
    },
    {
      key: 'attribution',
      label: '培养方案归属',
      value: (e) => ({
        text: attributionText(e),
        tone: e.attributions?.length ? 'ok' : 'muted',
      }),
    },
    {
      key: 'prior',
      label: '既往修读',
      value: (e) => ({
        text: priorText(e),
        tone: e.priorStudies?.some((p) => p.passed) ? 'warn' : 'muted',
      }),
    },
    {
      key: 'assessment',
      label: '考核方式',
      value: (e) => ({
        text: e.section.assessment || '待发布',
        tone: e.section.assessment ? undefined : 'muted',
      }),
    },
    {
      key: 'department',
      label: '开课单位',
      value: (e) => ({ text: e.section.department || '—' }),
    },
    {
      key: 'eligibility',
      label: '可选 / 可退状态',
      value: (e) => blocksText(e),
    },
  ];

  return defs.map((def) => {
    const values = list.map((e) => def.value(e));
    const unique = new Set(values.map((v) => v.text));
    return {
      key: def.key,
      label: def.label,
      values,
      hasDiff: list.length >= 2 && unique.size > 1,
    };
  });
});

const visibleRows = computed(() =>
  onlyDiff.value ? rows.value.filter((r) => r.hasDiff) : rows.value,
);

const diffCount = computed(() => rows.value.filter((r) => r.hasDiff).length);

const overlayDays = computed(() =>
  buildScheduleDays({
    official: props.official,
    candidates: props.entries,
    week: 0,
    parity: 'ALL',
  }),
);

const hasWeekend = computed(
  () =>
    (overlayDays.value[5]?.entries.length ?? 0) > 0 ||
    (overlayDays.value[6]?.entries.length ?? 0) > 0,
);
const visibleDays = computed(() =>
  hasWeekend.value ? overlayDays.value : overlayDays.value.slice(0, 5),
);
</script>

<template>
  <div class="cmp-wrap">
    <div class="cmp-toolbar">
      <div class="cmp-mode-group" role="tablist" aria-label="比较视图切换">
        <button
          type="button"
          role="tab"
          class="cmp-mode-btn"
          :class="{ active: viewMode === 'matrix' }"
          :aria-selected="viewMode === 'matrix'"
          @click="viewMode = 'matrix'"
        >
          差异对比矩阵
        </button>
        <button
          type="button"
          role="tab"
          class="cmp-mode-btn"
          :class="{ active: viewMode === 'grid' }"
          :aria-selected="viewMode === 'grid'"
          @click="viewMode = 'grid'"
        >
          同屏课表叠加
        </button>
      </div>

      <div class="cmp-toolbar-right">
        <span v-if="viewMode === 'matrix'" class="cmp-diff-stat">
          共发现 <strong>{{ diffCount }}</strong> 项差异
        </span>
        <el-checkbox v-if="viewMode === 'matrix'" v-model="onlyDiff" size="small">
          仅看差异项
        </el-checkbox>
        <span v-else class="cmp-grid-legend">
          <i class="cmp-dot official" />正式已选
          <template v-for="(e, idx) in entries" :key="e.section.id">
            <i class="cmp-dot" :class="`cand-${idx % 4}`" />方案{{ idx + 1 }}：{{
              e.section.name
            }}（{{ e.section.classCode }}班）
          </template>
        </span>
      </div>
    </div>

    <div v-if="viewMode === 'matrix'" class="cmp-table-scroll">
      <table class="cmp-table">
        <thead>
          <tr>
            <th class="cmp-dim-col">对比维度</th>
            <th v-for="(e, idx) in entries" :key="e.section.id" class="cmp-sec-col">
              <div class="cmp-sec-head">
                <div class="cmp-sec-title">
                  <span class="cmp-badge" :class="`cand-${idx % 4}`">方案 {{ idx + 1 }}</span>
                  <strong>{{ e.section.name }}</strong>
                  <el-tag v-if="e.section.source" size="small" type="success" effect="plain">
                    已选·{{ sourceLabel[e.section.source] }}
                  </el-tag>
                </div>
                <button
                  type="button"
                  class="cmp-remove-btn"
                  title="移出比较"
                  @click="emit('remove', e.section.id)"
                >
                  移出
                </button>
              </div>
              <div class="cmp-sec-actions">
                <el-button size="small" plain @click="emit('detail', e.section.id)">详情</el-button>
                <el-button
                  size="small"
                  :type="e.section.source ? 'default' : 'primary'"
                  :disabled="disabled || !!blocksOf(e).length"
                  @click="emit('action', e.section.id)"
                >
                  {{ e.section.source ? '退选' : '选这个班' }}
                </el-button>
              </div>
            </th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="!visibleRows.length">
            <td :colspan="entries.length + 1" class="cmp-empty">
              所选教学班在当前维度下完全一致。
            </td>
          </tr>
          <tr v-for="row in visibleRows" :key="row.key" :class="{ 'is-diff': row.hasDiff }">
            <th class="cmp-dim-cell">
              <span>{{ row.label }}</span>
              <span v-if="row.hasDiff" class="cmp-diff-dot" title="该维度存在差异">差异</span>
            </th>
            <td
              v-for="(cell, idx) in row.values"
              :key="`${row.key}-${idx}`"
              :class="cell.tone ? `tone-${cell.tone}` : ''"
            >
              {{ cell.text }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-else class="cmp-grid-wrap">
      <div class="cmp-grid" :style="{ '--cols': visibleDays.length }">
        <div class="cmp-periods">
          <span class="cmp-head-cell">节次</span>
          <span v-for="pt in PERIOD_TIMES" :key="pt.period" class="cmp-p cms-tabular">
            <b>{{ pt.period }}</b>
            <small>{{ pt.start }}</small>
          </span>
        </div>
        <div v-for="(day, index) in visibleDays" :key="index" class="cmp-day">
          <span class="cmp-head-cell">{{ days[index] }}</span>
          <div
            class="cmp-hours"
            :style="{ gridTemplateColumns: 'repeat(' + day.gridCols + ', minmax(0, 1fr))' }"
          >
            <div
              v-for="block in day.entries"
              :key="block.id"
              class="cmp-block"
              :class="[
                block.kind,
                block.kind === 'candidate' ? `cand-${(block.candidateIndex ?? 0) % 4}` : '',
              ]"
              :title="`${block.name}（${block.subtitle} · ${weeksLabel(block.meeting.weeks)} · ${block.meeting.room}）`"
              :style="{
                gridRow:
                  block.meeting.firstPeriod +
                  ' / span ' +
                  (block.meeting.lastPeriod - block.meeting.firstPeriod + 1),
                gridColumn: block.colStart + ' / span ' + block.colSpan,
              }"
            >
              <strong>{{ block.name }}</strong>
              <span>{{ block.subtitle }}</span>
              <small>{{ block.meeting.room }}</small>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.cmp-wrap {
  display: grid;
  gap: 12px;
}
.cmp-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
.cmp-mode-group {
  display: inline-flex;
  padding: 2px;
  border-radius: 6px;
  background: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-subtle);
}
.cmp-mode-btn {
  border: 0;
  background: transparent;
  padding: 5px 12px;
  border-radius: 5px;
  font-size: 13px;
  color: var(--cms-text-secondary);
  cursor: pointer;
}
.cmp-mode-btn.active {
  background: var(--cms-bg-surface);
  color: var(--cms-primary);
  font-weight: 600;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.08);
}
.cmp-toolbar-right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  font-size: 12.5px;
  color: var(--cms-text-secondary);
}
.cmp-diff-stat strong {
  color: var(--cms-primary);
}
.cmp-table-scroll {
  overflow-x: auto;
  border: 1px solid var(--cms-border-color);
  border-radius: 8px;
}
.cmp-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
  min-width: 600px;
}
.cmp-table th,
.cmp-table td {
  padding: 9px 12px;
  border-bottom: 1px solid var(--cms-border-subtle);
  border-right: 1px solid var(--cms-border-subtle);
  text-align: left;
  vertical-align: top;
}
.cmp-table th:last-child,
.cmp-table td:last-child {
  border-right: 0;
}
.cmp-table tbody tr:last-child th,
.cmp-table tbody tr:last-child td {
  border-bottom: 0;
}
.cmp-dim-col,
.cmp-dim-cell {
  width: 130px;
  min-width: 120px;
  background: var(--cms-bg-subtle);
  color: var(--cms-text-secondary);
  font-weight: 600;
}
.cmp-sec-col {
  min-width: 210px;
  background: var(--cms-bg-surface);
  font-weight: 400;
}
.cmp-sec-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}
.cmp-sec-title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.cmp-sec-title strong {
  font-size: 14px;
  color: var(--cms-text-primary);
}
.cmp-sec-actions {
  display: flex;
  gap: 6px;
}
.cmp-remove-btn {
  border: 0;
  background: transparent;
  color: var(--cms-text-muted);
  font-size: 12px;
  cursor: pointer;
  padding: 0;
  flex-shrink: 0;
}
.cmp-remove-btn:hover {
  color: var(--cms-danger);
  text-decoration: underline;
}
.cmp-badge {
  display: inline-block;
  padding: 1px 6px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 600;
  color: #ffffff;
}
.cmp-badge.cand-0,
.cmp-dot.cand-0 {
  background: #d97706;
}
.cmp-badge.cand-1,
.cmp-dot.cand-1 {
  background: #2563eb;
}
.cmp-badge.cand-2,
.cmp-dot.cand-2 {
  background: #7c3aed;
}
.cmp-badge.cand-3,
.cmp-dot.cand-3 {
  background: #db2777;
}
.cmp-dim-cell {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}
.cmp-diff-dot {
  padding: 0 5px;
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 600;
  background: var(--cms-warning-bg);
  color: var(--cms-warning);
}
.cmp-table tbody tr.is-diff td {
  background: color-mix(in srgb, var(--cms-warning-bg) 42%, var(--cms-bg-surface));
}
.cmp-table td.tone-ok {
  color: var(--cms-success);
  font-weight: 500;
}
.cmp-table td.tone-warn {
  color: var(--cms-warning);
  font-weight: 500;
}
.cmp-table td.tone-danger {
  color: var(--cms-danger);
  font-weight: 500;
}
.cmp-table td.tone-muted {
  color: var(--cms-text-muted);
}
.cmp-empty {
  text-align: center !important;
  color: var(--cms-text-muted);
  padding: 20px !important;
}
.cmp-grid-legend {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 10px;
  font-size: 12px;
}
.cmp-dot {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 2px;
  margin-right: 4px;
  vertical-align: middle;
}
.cmp-dot.official {
  background: var(--cms-block-official-border);
}
.cmp-grid-wrap {
  overflow-x: auto;
}
.cmp-grid {
  display: grid;
  grid-template-columns: 52px repeat(var(--cols, 5), minmax(110px, 1fr));
  min-width: 600px;
  border: 1px solid var(--cms-grid-border);
  border-radius: 6px;
  overflow: hidden;
  --cp: 36px;
}
.cmp-periods,
.cmp-day {
  min-width: 0;
  border-right: 1px solid var(--cms-grid-line);
}
.cmp-day:last-child {
  border-right: 0;
}
.cmp-head-cell,
.cmp-p {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  background: var(--cms-bg-subtle);
  color: var(--cms-text-secondary);
}
.cmp-head-cell {
  height: 28px;
  font-size: 12px;
  font-weight: 600;
}
.cmp-p {
  height: var(--cp);
  border-top: 1px solid var(--cms-grid-line);
  line-height: 1.15;
}
.cmp-p b {
  font-size: 11.5px;
}
.cmp-p small {
  font-size: 9.5px;
  color: var(--cms-text-muted);
}
.cmp-hours {
  display: grid;
  grid-template-rows: repeat(12, var(--cp));
  background: repeating-linear-gradient(
    to bottom,
    var(--cms-grid-line) 0 1px,
    transparent 1px var(--cp)
  );
}
.cmp-block {
  min-height: 0;
  margin: 1px;
  padding: 2px 4px;
  border-radius: 3px;
  overflow: hidden;
  font-size: 10.5px;
  line-height: 1.2;
}
.cmp-block strong,
.cmp-block span,
.cmp-block small {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.cmp-block.official {
  background: var(--cms-block-official-bg);
  border-left: 3px solid var(--cms-block-official-border);
  color: var(--cms-block-official-text);
}
.cmp-block.candidate.cand-0 {
  background: #fef3c7;
  border: 1px dashed #d97706;
  color: #92400e;
}
.cmp-block.candidate.cand-1 {
  background: #dbeafe;
  border: 1px dashed #2563eb;
  color: #1e40af;
}
.cmp-block.candidate.cand-2 {
  background: #ede9fe;
  border: 1px dashed #7c3aed;
  color: #5b21b6;
}
.cmp-block.candidate.cand-3 {
  background: #fce7f3;
  border: 1px dashed #db2777;
  color: #9d174d;
}
</style>
