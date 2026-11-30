<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import {
  days,
  sourceLabel,
  timeLabel,
  weeksLabel,
  type Entry,
  type Meeting,
  type Notice,
} from './types';
const props = defineProps<{
  official: Entry[];
  candidate?: Entry | null;
  weekCount: number;
  termId: number | null;
  notices?: Notice[];
}>();
const week = ref(0);
watch(
  () => props.termId,
  () => {
    week.value = 0;
  },
);
interface Block {
  id: string;
  name: string;
  subtitle: string;
  kind: 'official' | 'candidate' | 'previous';
  meeting: Meeting;
  lane: number;
}
const blocks = computed(() => {
  const result: Block[] = [];
  function add(entry: Entry, kind: 'official' | 'candidate') {
    entry.meetings.forEach((meeting, index) =>
      result.push({
        id: kind + '-' + entry.section.id + '-' + index,
        name: entry.section.name,
        kind,
        meeting,
        lane: 0,
        subtitle: kind === 'candidate' ? '候选预览' : sourceLabel[entry.section.source!],
      }),
    );
  }
  props.official.forEach((e) => add(e, 'official'));
  if (props.candidate && !props.official.some((e) => e.section.id === props.candidate?.section.id))
    add(props.candidate, 'candidate');
  if (week.value) {
    const latest = new Map<number, Notice>();
    const enrolledIds = new Set(props.official.map((entry) => entry.section.id));
    // 通知按发布顺序倒序返回，同一课时在指定周只展示最近发布的安排。
    for (const notice of props.notices || []) {
      if (
        enrolledIds.has(notice.sectionId) &&
        notice.weeks.includes(week.value) &&
        !latest.has(notice.meetingId)
      ) {
        latest.set(notice.meetingId, notice);
      }
    }
    for (const n of latest.values())
      if (n.kind !== 'ROOM')
        result.push({
          id: 'previous-' + n.id,
          name: n.name,
          subtitle: n.kind === 'CANCEL' ? '本周停课' : '原上课安排',
          kind: 'previous',
          lane: 0,
          meeting: { ...n, changeId: n.id },
        });
  }
  return days.map((_, i) => {
    const entries = result
      .filter(
        (b) => b.meeting.weekday === i + 1 && (!week.value || b.meeting.weeks.includes(week.value)),
      )
      .sort(
        (a, b) =>
          a.meeting.firstPeriod - b.meeting.firstPeriod ||
          b.meeting.lastPeriod - a.meeting.lastPeriod,
      );
    const ends: number[] = [];
    for (const b of entries) {
      const free = ends.findIndex((end) => end < b.meeting.firstPeriod);
      b.lane = free < 0 ? ends.length : free;
      ends[b.lane] = b.meeting.lastPeriod;
    }
    return { entries, lanes: Math.max(1, ends.length) };
  });
});
const other = computed(() =>
  [
    ...props.official,
    ...(props.candidate && !props.candidate.section.source ? [props.candidate] : []),
  ].filter((e) => e.section.timeKind !== 'FIXED'),
);
</script>
<template>
  <section class="en-grid">
    <div class="en-row">
      <h3>{{ candidate ? '课表预览' : '正式课表' }}</h3>
      <label
        >查看范围
        <select v-model.number="week">
          <option :value="0">整个学期</option>
          <option v-for="n in weekCount" :key="n" :value="n">第 {{ n }} 周</option>
        </select></label
      >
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
            :style="{ gridTemplateColumns: 'repeat(' + day.lanes + ', minmax(0,1fr))' }"
          >
            <div
              v-for="block in day.entries"
              :key="block.id"
              class="course-block"
              :class="block.kind"
              :style="{
                gridRow:
                  block.meeting.firstPeriod +
                  ' / span ' +
                  (block.meeting.lastPeriod - block.meeting.firstPeriod + 1),
                gridColumn: block.lane + 1,
              }"
            >
              <strong>{{ block.name }}</strong><span
                >{{ block.subtitle }} · {{ block.meeting.room }}</span
              ><small v-if="!week">{{ weeksLabel(block.meeting.weeks) }}</small>
              <small v-if="block.meeting.changeId && block.kind !== 'previous'">已变更</small>
            </div>
          </div>
        </div>
      </div>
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
