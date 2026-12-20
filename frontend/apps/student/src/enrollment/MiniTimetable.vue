<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { buildScheduleDays, nonFixedEntries, type ScheduleBlock } from './schedule';
import { weeksLabel, type Entry, type WeekParity } from './types';

const props = defineProps<{
  official: Entry[];
  hovered?: Entry | null;
  termId: number | null;
  disabled?: boolean;
  activeWeekday?: string;
  activePeriod?: string;
}>();

const emit = defineEmits<{
  drop: [sectionId: number];
  pickSlot: [weekday: number, period: number];
}>();

const dayLabels = ['一', '二', '三', '四', '五', '六', '日'];
const parity = ref<WeekParity>('ALL');
const dropMode = ref(false);
const parityOptions: { value: WeekParity; label: string }[] = [
  { value: 'ALL', label: '全部' },
  { value: 'ODD', label: '单周' },
  { value: 'EVEN', label: '双周' },
];

watch(
  () => props.official.length,
  (len) => {
    if (!len) dropMode.value = false;
  },
);

const credits = computed(() => props.official.reduce((sum, e) => sum + e.section.credits, 0));

const allDays = computed(() =>
  buildScheduleDays({
    official: props.official,
    candidate: dropMode.value ? null : (props.hovered ?? null),
    week: 0,
    parity: parity.value,
  }),
);

const hasWeekend = computed(
  () => (allDays.value[5]?.entries.length ?? 0) > 0 || (allDays.value[6]?.entries.length ?? 0) > 0,
);

const visibleDays = computed(() => (hasWeekend.value ? allDays.value : allDays.value.slice(0, 5)));

const nonFixedOfficial = computed(() => nonFixedEntries(props.official, null));

const hoveredStatus = computed(() => {
  const h = props.hovered;
  if (!h) return null;
  if (h.section.source) return { text: '已在当前课表中', tone: 'official' as const };
  if (h.section.timeKind !== 'FIXED') return { text: '无固定上课时间', tone: 'muted' as const };
  const conflict = h.check.schedule.some((a) => a.kind === 'CONFLICT');
  if (conflict) return { text: '与已选课时间冲突', tone: 'conflict' as const };
  const cross = h.check.schedule.some((a) => a.kind === 'CAMPUS_TRANSFER');
  if (cross) return { text: '相邻节次跨校区', tone: 'warn' as const };
  return { text: '无时间冲突', tone: 'ok' as const };
});

const activeSlotLabel = computed(() => {
  const wd = Number(props.activeWeekday);
  const p = Number(props.activePeriod);
  if (!Number.isInteger(wd) || wd < 1 || wd > 7 || !Number.isInteger(p) || p < 1 || p > 12) {
    return '';
  }
  return `周${dayLabels[wd - 1]} 第 ${p} 节`;
});

const conflictAlerts = computed(() =>
  (props.hovered?.check.schedule ?? []).filter((a) => a.kind === 'CONFLICT'),
);

function isConflictSourceBlock(block: ScheduleBlock, dayIndex: number) {
  if (block.kind !== 'official' || !block.sectionId || !conflictAlerts.value.length) return false;
  const weekday = dayIndex + 1;
  return conflictAlerts.value.some(
    (a) =>
      a.sectionId === block.sectionId &&
      a.weekday === weekday &&
      a.firstPeriod <= block.meeting.lastPeriod &&
      a.lastPeriod >= block.meeting.firstPeriod,
  );
}

function isSlotActive(dayIndex: number, period: number) {
  return (
    String(dayIndex + 1) === (props.activeWeekday || '') &&
    String(period) === (props.activePeriod || '')
  );
}

function onSlotClick(dayIndex: number, period: number) {
  if (dropMode.value || props.disabled) return;
  emit('pickSlot', dayIndex + 1, period);
}

function isConflictBlock(
  dayIndex: number,
  firstPeriod: number,
  lastPeriod: number,
  weeks: number[],
) {
  const day = allDays.value[dayIndex];
  if (!day) return false;
  return day.entries.some(
    (b) =>
      b.kind === 'official' &&
      b.meeting.firstPeriod <= lastPeriod &&
      b.meeting.lastPeriod >= firstPeriod &&
      b.meeting.weeks.some((w) => weeks.includes(w)),
  );
}
function toggleDropMode() {
  if (!props.official.length || props.disabled) return;
  dropMode.value = !dropMode.value;
}

function onBlockClick(block: ScheduleBlock) {
  if (!dropMode.value || props.disabled || block.kind !== 'official' || !block.sectionId) return;
  emit('drop', block.sectionId);
}

function onNonFixedDrop(sectionId: number) {
  if (!dropMode.value || props.disabled) return;
  emit('drop', sectionId);
}
</script>

<template>
  <aside class="mini-tt" :class="{ 'drop-mode': dropMode }" aria-label="本学期课表预览">
    <div class="mini-tt-head">
      <div class="mini-tt-title">
        <strong>课表预览</strong>
        <span class="mini-tt-stat cms-tabular">{{ official.length }} 门 · {{ credits }} 学分</span>
      </div>
      <router-link class="mini-tt-link" :to="{ path: '/timetable', query: { termId } }">
        完整课表 →
      </router-link>
    </div>

    <div class="mini-tt-controls">
      <div class="mini-parity-group" role="group" aria-label="单双周筛选">
        <button
          v-for="opt in parityOptions"
          :key="opt.value"
          type="button"
          class="mini-parity-btn"
          :class="{ active: parity === opt.value }"
          @click="parity = opt.value"
        >
          {{ opt.label }}
        </button>
      </div>
      <span v-if="nonFixedOfficial.length" class="mini-nonfixed">
        另含 {{ nonFixedOfficial.length }} 门无固定时间
      </span>
    </div>

    <div
      class="mini-tt-status"
      :class="
        dropMode ? 'drop' : hoveredStatus ? hoveredStatus.tone : activeSlotLabel ? 'slot' : 'idle'
      "
      role="status"
    >
      <template v-if="dropMode">
        <span class="mini-tt-hint">退选模式：点击下方课表卡片即可退选</span>
      </template>
      <template v-else-if="hovered && hoveredStatus">
        <span class="mini-tt-hover-name">{{ hovered.section.name }}</span>
        <span class="mini-tt-badge">{{ hoveredStatus.text }}</span>
      </template>
      <template v-else-if="activeSlotLabel">
        <span class="mini-tt-hint">已按空位筛选：{{ activeSlotLabel }}</span>
        <span class="mini-tt-badge">再点取消</span>
      </template>
      <span v-else class="mini-tt-hint">悬停教学班预览冲突 · 点击空白格按空位找课</span>
    </div>

    <div class="mini-grid" :style="{ '--cols': visibleDays.length }">
      <div class="mini-periods">
        <span class="mini-head-cell" />
        <span v-for="p in 12" :key="p" class="mini-p cms-tabular">{{ p }}</span>
      </div>
      <div v-for="(day, index) in visibleDays" :key="index" class="mini-day">
        <span class="mini-head-cell">{{ dayLabels[index] }}</span>
        <div
          class="mini-hours"
          :style="{ gridTemplateColumns: 'repeat(' + day.gridCols + ', minmax(0, 1fr))' }"
        >
          <button
            v-for="p in 12"
            :key="`slot-${index}-${p}`"
            type="button"
            class="mini-slot-cell"
            :class="{ active: isSlotActive(index, p), disabled: dropMode || disabled }"
            :disabled="dropMode || disabled"
            :aria-label="`查找周${dayLabels[index]}第${p}节空闲课程`"
            :title="
              dropMode
                ? undefined
                : isSlotActive(index, p)
                  ? `取消按周${dayLabels[index]}第${p}节筛选`
                  : `点击查找周${dayLabels[index]}第${p}节无冲突课程`
            "
            :style="{ gridRow: String(p), gridColumn: '1 / -1' }"
            @click="onSlotClick(index, p)"
          />
          <div
            v-for="block in day.entries"
            :key="block.id"
            class="mini-block"
            :class="[
              block.kind,
              block.parity !== 'ALL' ? 'parity-' + block.parity.toLowerCase() : '',
              dropMode && block.kind === 'official' ? 'droppable' : '',
              isConflictSourceBlock(block, index) ? 'conflict-source' : '',
              block.kind === 'candidate' &&
              isConflictBlock(
                index,
                block.meeting.firstPeriod,
                block.meeting.lastPeriod,
                block.meeting.weeks,
              )
                ? 'conflict'
                : '',
            ]"
            :role="dropMode && block.kind === 'official' ? 'button' : undefined"
            :tabindex="dropMode && block.kind === 'official' ? 0 : undefined"
            :aria-label="dropMode && block.kind === 'official' ? `退选 ${block.name}` : undefined"
            :title="
              dropMode && block.kind === 'official'
                ? `点击退选：${block.name}`
                : `${block.name}（${weeksLabel(block.meeting.weeks)} · ${block.meeting.room}）`
            "
            :style="{
              gridRow:
                block.meeting.firstPeriod +
                ' / span ' +
                (block.meeting.lastPeriod - block.meeting.firstPeriod + 1),
              gridColumn: block.colStart + ' / span ' + block.colSpan,
            }"
            @click="onBlockClick(block)"
            @keydown.enter.prevent="onBlockClick(block)"
            @keydown.space.prevent="onBlockClick(block)"
          >
            <i
              v-if="dropMode && block.kind === 'official'"
              class="mini-drop-badge"
              aria-hidden="true"
              >×</i
            >
            <i class="mini-parity-tag" :class="block.parity.toLowerCase()">
              {{ block.parity === 'ODD' ? '单' : block.parity === 'EVEN' ? '双' : '每' }}
            </i>
            <span>{{ block.name }}</span>
          </div>
        </div>
      </div>
    </div>

    <div v-if="dropMode && nonFixedOfficial.length" class="mini-nonfixed-drop">
      <span class="mini-nonfixed-label">无固定时间（点击退选）：</span>
      <div class="mini-nonfixed-list">
        <button
          v-for="e in nonFixedOfficial"
          :key="e.section.id"
          type="button"
          class="mini-nonfixed-chip"
          :disabled="disabled"
          @click="onNonFixedDrop(e.section.id)"
        >
          <span>{{ e.section.name }}</span>
          <i aria-hidden="true">×</i>
        </button>
      </div>
    </div>

    <div class="mini-tt-foot">
      <div class="mini-legends">
        <span class="mini-legend"><i class="dot official" />每周</span>
        <span class="mini-legend"><i class="dot odd" />单周</span>
        <span class="mini-legend"><i class="dot even" />双周</span>
        <span class="mini-legend"><i class="dot candidate" />预览</span>
        <span class="mini-legend"><i class="dot conflict" />冲突</span>
      </div>
      <button
        type="button"
        class="mini-drop-toggle"
        :class="{ active: dropMode }"
        :aria-pressed="dropMode"
        :disabled="!official.length || disabled"
        @click="toggleDropMode"
      >
        {{ dropMode ? '退出退选' : '退选' }}
      </button>
    </div>
  </aside>
</template>

<style scoped>
.mini-tt {
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 8px;
  padding: 12px;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}
.mini-tt.drop-mode {
  border-color: var(--cms-danger);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--cms-danger) 12%, transparent);
}
.mini-tt-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
}
.mini-drop-toggle {
  border: 1px solid color-mix(in srgb, var(--cms-danger) 45%, var(--cms-border-color));
  background: transparent;
  color: var(--cms-danger);
  border-radius: 5px;
  padding: 2px 8px;
  font-size: 12px;
  font-weight: 500;
  line-height: 1.4;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease,
    border-color 0.15s ease;
}
.mini-drop-toggle:hover:not(:disabled) {
  background: var(--cms-danger-bg);
}
.mini-drop-toggle.active {
  background: var(--cms-danger);
  border-color: var(--cms-danger);
  color: #ffffff;
}
.mini-drop-toggle.active:hover:not(:disabled) {
  opacity: 0.92;
}
.mini-drop-toggle:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.mini-tt-title {
  display: flex;
  align-items: baseline;
  gap: 8px;
}
.mini-tt-title strong {
  font-size: 14px;
  color: var(--cms-text-primary);
}
.mini-tt-stat {
  font-size: 12px;
  color: var(--cms-text-secondary);
}
.mini-tt-link {
  font-size: 12px;
  color: var(--cms-link-color);
  text-decoration: none;
}
.mini-tt-link:hover {
  text-decoration: underline;
}
.mini-tt-controls {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}
.mini-parity-group {
  display: inline-flex;
  padding: 2px;
  border-radius: 6px;
  background: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-subtle);
}
.mini-parity-btn {
  border: 0;
  background: transparent;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 11.5px;
  color: var(--cms-text-secondary);
  cursor: pointer;
}
.mini-parity-btn.active {
  background: var(--cms-bg-surface);
  color: var(--cms-primary);
  font-weight: 600;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.08);
}
.mini-nonfixed {
  font-size: 11px;
  color: var(--cms-text-muted);
}
.mini-tt-status {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 28px;
  padding: 4px 8px;
  margin-bottom: 8px;
  border-radius: 5px;
  background: var(--cms-bg-subtle);
  font-size: 12px;
  color: var(--cms-text-muted);
}
.mini-tt-status.ok {
  background: var(--cms-success-bg);
  color: var(--cms-success);
}
.mini-tt-status.conflict,
.mini-tt-status.drop {
  background: var(--cms-danger-bg);
  color: var(--cms-danger);
  font-weight: 500;
}
.mini-tt-status.warn {
  background: var(--cms-warning-bg);
  color: var(--cms-warning);
}
.mini-tt-status.slot {
  background: var(--cms-primary-soft);
  color: var(--cms-primary);
  font-weight: 500;
}
.mini-tt-hover-name {
  font-weight: 600;
  color: var(--cms-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.mini-tt-badge {
  flex-shrink: 0;
  font-weight: 500;
}
.mini-tt-hint {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.mini-grid {
  display: grid;
  grid-template-columns: 22px repeat(var(--cols, 5), minmax(0, 1fr));
  border: 1px solid var(--cms-grid-border);
  border-radius: 4px;
  overflow: hidden;
  --mp: 24px;
  --mh: 24px;
}
.mini-periods,
.mini-day {
  min-width: 0;
  border-right: 1px solid var(--cms-grid-line);
}
.mini-day:last-child {
  border-right: 0;
}
.mini-head-cell,
.mini-p {
  display: grid;
  place-items: center;
  font-size: 11px;
  color: var(--cms-text-muted);
  background: var(--cms-bg-subtle);
}
.mini-head-cell {
  height: var(--mh);
  font-weight: 600;
}
.mini-p {
  height: var(--mp);
  border-top: 1px solid var(--cms-grid-line);
}
.mini-hours {
  position: relative;
  display: grid;
  grid-template-rows: repeat(12, var(--mp));
  background: repeating-linear-gradient(
    to bottom,
    var(--cms-grid-line) 0 1px,
    transparent 1px var(--mp)
  );
}
.mini-slot-cell {
  position: relative;
  z-index: 1;
  border: 0;
  padding: 0;
  margin: 0;
  background: transparent;
  cursor: pointer;
  transition: background-color 0.12s ease;
}
.mini-slot-cell:hover:not(:disabled) {
  background: color-mix(in srgb, var(--cms-primary) 12%, transparent);
}
.mini-slot-cell:hover:not(:disabled)::after {
  content: '+';
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  font-size: 11px;
  font-weight: 700;
  color: var(--cms-primary);
}
.mini-slot-cell.active {
  background: color-mix(in srgb, var(--cms-primary) 20%, transparent);
  box-shadow: inset 0 0 0 1px var(--cms-primary);
}
.mini-slot-cell.active::after {
  content: '✓';
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  font-size: 10px;
  font-weight: 700;
  color: var(--cms-primary);
}
.mini-slot-cell.active:hover:not(:disabled) {
  background: var(--cms-danger-bg);
  box-shadow: inset 0 0 0 1px var(--cms-danger);
}
.mini-slot-cell.active:hover:not(:disabled)::after {
  content: '×';
  font-size: 12px;
  color: var(--cms-danger);
}
.mini-slot-cell.disabled {
  cursor: default;
}
.mini-block {
  position: relative;
  z-index: 2;
  min-height: 0;
  margin: 1px;
  padding: 2px 3px 11px;
  border-radius: 3px;
  overflow: hidden;
  line-height: 1.15;
  font-size: 10px;
  font-weight: 600;
  background: var(--cms-block-official-bg);
  border-left: 2px solid var(--cms-block-official-border);
  color: var(--cms-block-official-text);
}
.mini-block.official.parity-odd {
  background: #eff6ff;
  border-left-color: #2563eb;
  color: #1e40af;
}
.mini-block.official.parity-even {
  background: #f5f3ff;
  border-left-color: #7c3aed;
  color: #5b21b6;
}
.mini-block span {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.mini-parity-tag {
  position: absolute;
  right: 2px;
  bottom: 1px;
  padding: 0 3px;
  border-radius: 2px;
  font-style: normal;
  font-size: 8.5px;
  line-height: 1.25;
  font-weight: 700;
}
.mini-parity-tag.all {
  background: var(--cms-block-official-border);
  color: #ffffff;
}
.mini-parity-tag.odd {
  background: #2563eb;
  color: #ffffff;
}
.mini-parity-tag.even {
  background: #7c3aed;
  color: #ffffff;
}
.mini-block.candidate {
  background: var(--cms-block-candidate-bg);
  border: 1px dashed var(--cms-block-candidate-border);
  color: var(--cms-block-candidate-text);
}
.mini-block.candidate.conflict {
  background: var(--cms-danger-bg);
  border: 1px dashed var(--cms-danger);
  color: var(--cms-danger);
}
.mini-block.official.conflict-source {
  z-index: 3;
  box-shadow:
    0 0 0 2px var(--cms-danger),
    0 2px 8px color-mix(in srgb, var(--cms-danger) 28%, transparent);
  animation: mini-conflict-pulse 1.1s ease-in-out infinite;
}
@keyframes mini-conflict-pulse {
  0%,
  100% {
    box-shadow:
      0 0 0 2px var(--cms-danger),
      0 2px 6px color-mix(in srgb, var(--cms-danger) 24%, transparent);
  }
  50% {
    box-shadow:
      0 0 0 3px var(--cms-danger),
      0 0 12px color-mix(in srgb, var(--cms-danger) 42%, transparent);
  }
}
.mini-block.official.droppable {
  cursor: pointer;
  outline: 1px dashed color-mix(in srgb, var(--cms-danger) 55%, transparent);
  outline-offset: -1px;
  transition:
    transform 0.12s ease,
    background-color 0.12s ease,
    outline-color 0.12s ease;
}
.mini-block.official.droppable:hover,
.mini-block.official.droppable:focus-visible {
  background: var(--cms-danger-bg);
  border-left-color: var(--cms-danger);
  color: var(--cms-danger);
  outline-color: var(--cms-danger);
}
.mini-drop-badge {
  position: absolute;
  top: 1px;
  right: 2px;
  width: 13px;
  height: 13px;
  border-radius: 999px;
  display: grid;
  place-items: center;
  font-style: normal;
  font-size: 10px;
  line-height: 1;
  font-weight: 700;
  background: var(--cms-danger);
  color: #ffffff;
}
.mini-nonfixed-drop {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--cms-border-subtle);
  display: grid;
  gap: 6px;
}
.mini-nonfixed-label {
  font-size: 11px;
  color: var(--cms-danger);
  font-weight: 500;
}
.mini-nonfixed-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.mini-nonfixed-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px dashed var(--cms-danger);
  background: var(--cms-danger-bg);
  color: var(--cms-danger);
  font-size: 11.5px;
  cursor: pointer;
}
.mini-nonfixed-chip i {
  font-style: normal;
  font-weight: 700;
}
.mini-nonfixed-chip:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.mini-tt-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
  font-size: 11px;
  color: var(--cms-text-muted);
}
.mini-legends {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 10px;
}
.mini-legend {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.mini-legend .dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 2px;
}
.dot.official {
  background: var(--cms-block-official-border);
}
.dot.odd {
  background: #2563eb;
}
.dot.even {
  background: #7c3aed;
}
.dot.candidate {
  background: var(--cms-block-candidate-border);
}
.dot.conflict {
  background: var(--cms-danger);
}
</style>
