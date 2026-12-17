<script setup lang="ts">
import { ElOption, ElSelect } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { buildScheduleDays, nonFixedEntries } from './schedule';
import {
  days,
  sourceLabel,
  timeLabel,
  weeksLabel,
  type Entry,
  type Notice,
  type WeekParity,
} from './types';

const props = defineProps<{
  official: Entry[];
  candidate?: Entry | null;
  weekCount: number;
  termId: number | null;
  notices?: Notice[];
}>();

const week = ref(0);
const parity = ref<WeekParity>('ALL');
const parityOptions: { value: WeekParity; label: string }[] = [
  { value: 'ALL', label: '全部' },
  { value: 'ODD', label: '单周' },
  { value: 'EVEN', label: '双周' },
];

watch(
  () => props.termId,
  () => {
    week.value = 0;
    parity.value = 'ALL';
  },
);

watch(week, (val) => {
  if (val !== 0) parity.value = 'ALL';
});

function selectParity(next: WeekParity) {
  parity.value = next;
  if (next !== 'ALL') week.value = 0;
}

const blocks = computed(() =>
  buildScheduleDays({
    official: props.official,
    candidate: props.candidate,
    week: week.value,
    parity: parity.value,
    notices: props.notices,
  }),
);
const other = computed(() => nonFixedEntries(props.official, props.candidate));
</script>
<template>
  <section class="en-grid">
    <div class="en-row">
      <h3>{{ candidate ? '课表预览' : '正式课表' }}</h3>
      <div class="en-scope">
        <div class="en-parity-group" role="group" aria-label="单双周视图">
          <button
            v-for="opt in parityOptions"
            :key="opt.value"
            type="button"
            class="en-parity-btn"
            :class="{ active: !week && parity === opt.value }"
            @click="selectParity(opt.value)"
          >
            {{ opt.label }}
          </button>
        </div>
        <span>查看范围</span>
        <el-select v-model="week" size="small" aria-label="查看范围" style="width: 126px">
          <el-option :value="0" label="整个学期" />
          <el-option v-for="n in weekCount" :key="n" :value="n" :label="`第 ${n} 周`" />
        </el-select>
      </div>
    </div>
    <p v-if="candidate" class="en-muted">候选预览不占名额。蓝绿色为正式课程，金色为候选教学班。</p>
    <div class="grid-scroll" tabindex="0" aria-label="每周课程表，可横向滚动">
      <div class="week-grid">
        <div class="periods">
          <b>节次</b><span v-for="p in 12" :key="p">{{ p }}</span>
        </div>
        <div v-for="(day, index) in blocks" :key="index" class="grid-day">
          <b>{{ days[index] }}</b>
          <div
            class="grid-hours"
            :style="{ gridTemplateColumns: 'repeat(' + day.gridCols + ', minmax(0,1fr))' }"
          >
            <div
              v-for="block in day.entries"
              :key="block.id"
              class="course-block"
              :class="[
                block.kind,
                block.parity !== 'ALL' ? 'parity-' + block.parity.toLowerCase() : '',
              ]"
              :style="{
                gridRow:
                  block.meeting.firstPeriod +
                  ' / span ' +
                  (block.meeting.lastPeriod - block.meeting.firstPeriod + 1),
                gridColumn: block.colStart + ' / span ' + block.colSpan,
              }"
            >
              <strong>{{ block.name }}</strong>
              <span>{{ block.subtitle }} · {{ block.meeting.room }}</span>
              <small v-if="!week">{{ weeksLabel(block.meeting.weeks) }}</small>
              <small v-if="block.meeting.changeId && block.kind !== 'previous'">已变更</small>
              <em class="parity-badge" :class="block.parity.toLowerCase()">
                {{ block.parity === 'ODD' ? '单周' : block.parity === 'EVEN' ? '双周' : '每周' }}
              </em>
            </div>
          </div>
        </div>
      </div>
    </div>
    <div class="en-grid-legend">
      <span><i class="leg-dot official" />每周</span>
      <span><i class="leg-dot odd" />单周</span>
      <span><i class="leg-dot even" />双周</span>
      <span v-if="candidate"><i class="leg-dot candidate" />候选预览</span>
    </div>
    <div v-if="other.length" class="nonfixed">
      <h4>无固定上课时间</h4>
      <p v-for="e in other" :key="e.section.id">
        <strong>{{ e.section.name }}</strong> · {{ timeLabel[e.section.timeKind] }} ·
        {{ e.section.source ? sourceLabel[e.section.source] : '候选预览' }} · 请自行核对时间
      </p>
    </div>
  </section>
</template>
