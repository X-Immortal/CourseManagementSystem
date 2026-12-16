<script setup lang="ts">
import { computed, ref } from 'vue';
import { buildScheduleDays, nonFixedEntries } from './schedule';
import { weeksLabel, type Entry, type WeekParity } from './types';

const props = defineProps<{
  official: Entry[];
  hovered?: Entry | null;
  termId: number | null;
}>();

const dayLabels = ['一', '二', '三', '四', '五', '六', '日'];
const parity = ref<WeekParity>('ALL');
const parityOptions: { value: WeekParity; label: string }[] = [
  { value: 'ALL', label: '全部' },
  { value: 'ODD', label: '单周' },
  { value: 'EVEN', label: '双周' },
];

const credits = computed(() => props.official.reduce((sum, e) => sum + e.section.credits, 0));

const allDays = computed(() =>
  buildScheduleDays({
    official: props.official,
    candidate: props.hovered ?? null,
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
</script>

<template>
  <aside class="mini-tt" aria-label="本学期课表预览">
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

    <div class="mini-tt-status" :class="hoveredStatus?.tone ?? 'idle'">
      <template v-if="hovered && hoveredStatus">
        <span class="mini-tt-hover-name">{{ hovered.section.name }}</span>
        <span class="mini-tt-badge">{{ hoveredStatus.text }}</span>
      </template>
      <span v-else class="mini-tt-hint">悬停左侧教学班，实时预览时间段与冲突</span>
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
          :style="{ gridTemplateColumns: 'repeat(' + day.lanes + ', minmax(0, 1fr))' }"
        >
          <div
            v-for="block in day.entries"
            :key="block.id"
            class="mini-block"
            :class="[
              block.kind,
              block.parity !== 'ALL' ? 'parity-' + block.parity.toLowerCase() : '',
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
            :title="`${block.name}（${weeksLabel(block.meeting.weeks)} · ${block.meeting.room}）`"
            :style="{
              gridRow:
                block.meeting.firstPeriod +
                ' / span ' +
                (block.meeting.lastPeriod - block.meeting.firstPeriod + 1),
              gridColumn: block.lane + 1,
            }"
          >
            <i class="mini-parity-tag" :class="block.parity.toLowerCase()">
              {{ block.parity === 'ODD' ? '单' : block.parity === 'EVEN' ? '双' : '每' }}
            </i>
            <span>{{ block.name }}</span>
          </div>
        </div>
      </div>
    </div>

    <div class="mini-tt-foot">
      <span class="mini-legend"><i class="dot official" />每周</span>
      <span class="mini-legend"><i class="dot odd" />单周</span>
      <span class="mini-legend"><i class="dot even" />双周</span>
      <span class="mini-legend"><i class="dot candidate" />预览</span>
      <span class="mini-legend"><i class="dot conflict" />冲突</span>
    </div>
  </aside>
</template>

<style scoped>
.mini-tt {
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 8px;
  padding: 12px;
}
.mini-tt-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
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
.mini-tt-status.conflict {
  background: var(--cms-danger-bg);
  color: var(--cms-danger);
}
.mini-tt-status.warn {
  background: var(--cms-warning-bg);
  color: var(--cms-warning);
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
  display: grid;
  grid-template-rows: repeat(12, var(--mp));
  background: repeating-linear-gradient(
    to bottom,
    var(--cms-grid-line) 0 1px,
    transparent 1px var(--mp)
  );
}
.mini-block {
  position: relative;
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
.mini-tt-foot {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 10px;
  margin-top: 8px;
  font-size: 11px;
  color: var(--cms-text-muted);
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
