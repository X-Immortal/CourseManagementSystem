<script setup lang="ts">
import { computed } from 'vue';
import type { GridBlock } from '../blocks';
import { PERIOD_COUNT, formatPeriods, weekdayLabel } from '../schedule';

const props = withDefaults(
  defineProps<{
    blocks: GridBlock[];
    caption: string;
    interactive?: boolean;
    dense?: boolean;
  }>(),
  { interactive: false, dense: false },
);

const emit = defineEmits<{ select: [sectionId: number] }>();

const periods = Array.from({ length: PERIOD_COUNT }, (_, index) => index + 1);

interface PlacedBlock extends GridBlock {
  lane: number;
}

interface DayColumn {
  day: number;
  laneCount: number;
  items: PlacedBlock[];
}

const columns = computed<DayColumn[]>(() => {
  const days = [1, 2, 3, 4, 5];
  for (const weekend of [6, 7]) {
    if (props.blocks.some((block) => block.weekday === weekend)) days.push(weekend);
  }
  return days.map((day) => {
    const sorted = props.blocks
      .filter((block) => block.weekday === day)
      .sort((a, b) => a.firstPeriod - b.firstPeriod || b.lastPeriod - a.lastPeriod);
    const laneEnds: number[] = [];
    const items = sorted.map<PlacedBlock>((block) => {
      let lane = laneEnds.findIndex((end) => end < block.firstPeriod);
      if (lane === -1) {
        lane = laneEnds.length;
        laneEnds.push(block.lastPeriod);
      } else {
        laneEnds[lane] = block.lastPeriod;
      }
      return { ...block, lane };
    });
    return { day, laneCount: Math.max(laneEnds.length, 1), items };
  });
});

function ariaLabel(block: GridBlock): string {
  return [
    weekdayLabel(block.weekday),
    formatPeriods(block.firstPeriod, block.lastPeriod),
    `《${block.title}》`,
    ...block.badges,
    ...block.meta,
    block.conflict ? '存在确定冲突' : '',
  ]
    .filter(Boolean)
    .join('，');
}

function handleSelect(block: GridBlock): void {
  if (props.interactive) emit('select', block.sectionId);
}
</script>

<template>
  <figure class="tt" :class="{ 'tt--dense': dense }">
    <figcaption class="tt-sr">{{ caption }}</figcaption>
    <div class="tt-scroll">
      <div class="tt-grid" :style="{ '--tt-days': columns.length }">
        <div class="tt-corner" aria-hidden="true">节</div>
        <div v-for="column in columns" :key="`h-${column.day}`" class="tt-dayhead">
          {{ weekdayLabel(column.day) }}
        </div>

        <div class="tt-periods" aria-hidden="true">
          <div
            v-for="period in periods"
            :key="period"
            class="tt-period"
            :class="{ 'tt-break': period === 4 || period === 8 }"
          >
            {{ period }}
          </div>
        </div>

        <div
          v-for="column in columns"
          :key="`d-${column.day}`"
          class="tt-day"
          role="group"
          :aria-label="`${weekdayLabel(column.day)}，${column.items.length} 项`"
          :style="{ gridTemplateColumns: `repeat(${column.laneCount}, minmax(0, 1fr))` }"
        >
          <div
            v-for="period in periods"
            :key="period"
            class="tt-cell"
            :class="{ 'tt-break': period === 4 || period === 8 }"
            :style="{ gridRow: period, gridColumn: '1 / -1' }"
            aria-hidden="true"
          />
          <component
            :is="interactive ? 'button' : 'div'"
            v-for="block in column.items"
            :key="block.key"
            :type="interactive ? 'button' : undefined"
            class="tt-block"
            :class="[
              `tt-block--${block.tone}`,
              { 'is-conflict': block.conflict, 'is-focused': block.focused },
            ]"
            :style="{
              gridRow: `${block.firstPeriod} / ${block.lastPeriod + 1}`,
              gridColumn: block.lane + 1,
            }"
            :aria-label="ariaLabel(block)"
            :title="ariaLabel(block)"
            @click="handleSelect(block)"
          >
            <span v-if="block.badges.length" class="tt-badges">
              <span
                v-for="badge in block.badges"
                :key="badge"
                class="tt-badge"
                :class="{ 'tt-badge--alert': badge === '确定冲突' }"
                >{{ badge }}</span
              >
            </span>
            <strong class="tt-title">{{ block.title }}</strong>
            <span v-for="line in block.meta" :key="line" class="tt-meta">{{ line }}</span>
          </component>
        </div>
      </div>
    </div>
  </figure>
</template>

<style scoped>
.tt {
  --tt-row: 44px;
  margin: 0;
}

.tt--dense {
  --tt-row: 36px;
}

.tt-sr {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
  white-space: nowrap;
}

.tt-scroll {
  overflow-x: auto;
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  background: var(--cms-bg-surface);
}

.tt-grid {
  display: grid;
  grid-template-columns: 28px repeat(var(--tt-days), minmax(104px, 1fr));
  grid-template-rows: 30px auto;
  min-width: calc(28px + var(--tt-days) * 104px);
}

.tt-corner,
.tt-dayhead {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
  color: var(--cms-text-secondary);
  background: var(--cms-bg-subtle);
  border-bottom: 1px solid var(--cms-border-color);
}

.tt-dayhead {
  border-left: 1px solid var(--cms-border-color);
}

.tt-periods,
.tt-day {
  display: grid;
  grid-template-rows: repeat(12, var(--tt-row));
}

.tt-period {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  color: var(--cms-text-muted);
  font-variant-numeric: tabular-nums;
  border-bottom: 1px solid #edf1f6;
}

.tt-day {
  border-left: 1px solid var(--cms-border-color);
  column-gap: 2px;
  padding: 0 2px;
}

.tt-cell {
  border-bottom: 1px solid #edf1f6;
  margin: 0 -2px;
}

.tt-break {
  border-bottom-color: var(--cms-border-strong);
}

.tt-block {
  position: relative;
  z-index: 1;
  margin: 2px 0;
  padding: 3px 5px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 1px;
  min-width: 0;
  overflow: hidden;
  text-align: left;
  font: inherit;
  font-size: 11px;
  line-height: 1.3;
  color: var(--cms-text-primary);
  border: 1px solid transparent;
  border-left-width: 3px;
  border-radius: 3px;
}

button.tt-block {
  cursor: pointer;
}

button.tt-block:hover {
  filter: brightness(0.97);
}

.tt-block--self {
  background: #eef4ff;
  border-color: #bcd0f5;
  border-left-color: #2f5bd3;
}

.tt-block--assigned {
  background: #f1effa;
  border-color: #cfc8ea;
  border-left-color: #5b4bb7;
}

.tt-block--preview {
  z-index: 2;
  background: repeating-linear-gradient(-45deg, #ffffff, #ffffff 6px, #f3f6fc 6px, #f3f6fc 12px);
  border: 1.5px dashed var(--cms-primary);
  border-left-width: 3px;
  border-left-style: dashed;
}

.tt-block--cancelled {
  background: repeating-linear-gradient(-45deg, #f6f7f9, #f6f7f9 5px, #eceff3 5px, #eceff3 10px);
  border-color: #d5dae1;
  border-left-color: #8a94a3;
  color: var(--cms-text-muted);
}

.tt-block--cancelled .tt-title {
  text-decoration: line-through;
}

.tt-block--moved-out {
  background: #fffaf0;
  border: 1px dashed #d7a24a;
  border-left: 3px dashed #b7791f;
  color: #7c5a1a;
}

.tt-block.is-conflict {
  background: #fdf0f0;
  border-color: #e7a4a4;
  border-left-color: #c53030;
  box-shadow: inset 0 0 0 1px #e7a4a4;
}

.tt-block--preview.is-conflict {
  border-color: #c53030;
}

.tt-block.is-focused:not(.tt-block--preview) {
  box-shadow: 0 0 0 2px #1e40af33;
}

.tt-badges {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
}

.tt-badge {
  padding: 0 3px;
  font-size: 10px;
  line-height: 15px;
  border-radius: 2px;
  background: #ffffffcc;
  border: 1px solid #0f172a1f;
  color: var(--cms-text-secondary);
  white-space: nowrap;
}

.tt-badge--alert {
  background: #c53030;
  border-color: #c53030;
  color: #ffffff;
}

.tt-title {
  font-weight: 600;
  font-size: 12px;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tt-meta {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: inherit;
  opacity: 0.85;
  font-variant-numeric: tabular-nums;
}
</style>
