<script setup lang="ts">
import { ElButton } from 'element-plus';
import { computed, onMounted, onUnmounted } from 'vue';
import { useTimetable } from './useTimetable';
import {
  actionLabel,
  noticeLabel,
  scheduleOf,
  sourceLabel,
  stamp,
  timeLabelOf,
  weeksLabel,
} from './types';
import ScheduleGrid from './ScheduleGrid.vue';
import './enrollment.css';
const {
  term,
  termId,
  official,
  notices,
  history,
  load,
  read,
  loading,
  error,
  noticeError,
  marking,
} = useTimetable();
const credits = computed(() => official.value.reduce((sum, e) => sum + e.section.credits, 0));
const unscheduled = computed(() => official.value.filter((e) => e.section.timeKind !== 'FIXED'));
const currentWeekInfo = computed(() => {
  const t = term.value;
  if (!t?.startsOn) return { inTerm: false, label: '当前教学周未知（显示整学期概览）' };
  const start = new Date(`${t.startsOn}T00:00:00`);
  if (Number.isNaN(start.getTime())) return { inTerm: false, label: '当前教学周未知' };
  const diffDays = Math.floor((Date.now() - start.getTime()) / 86_400_000);
  const week = Math.floor(diffDays / 7) + 1;
  if (week >= 1 && week <= t.weekCount) {
    return { inTerm: true, label: `当前第 ${week} 教学周` };
  }
  return { inTerm: false, label: '当前不在教学周内（显示整学期概览）' };
});
function onSynced() {
  void load();
}
onMounted(() => window.addEventListener('cms:school-sync-updated', onSynced));
onUnmounted(() => window.removeEventListener('cms:school-sync-updated', onSynced));
</script>
<template>
  <div class="en-work">
    <div class="en-row">
      <h1>我的课表</h1>
      <el-button :disabled="loading" @click="load">刷新课表</el-button>
    </div>
    <p v-if="loading" class="en-panel" role="status">正在读取正式课表…</p>
    <div v-else-if="error" class="en-panel" role="alert">
      {{ error }} <el-button @click="load">重新加载</el-button>
    </div>
    <template v-else-if="term">
      <p class="en-muted">
        {{ term.name }} · {{ currentWeekInfo.label }} · 已选 {{ official.length }} 个教学班 ·
        {{ credits }} 学分
      </p>
      <div class="en-panel">
        <ScheduleGrid
          :official="official"
          :notices="notices"
          :term-id="termId"
          :week-count="term.weekCount"
        />
        <div v-if="unscheduled.length" class="en-unscheduled">
          <strong>无固定上课时间 / 自由时间课程：</strong>
          <span v-for="u in unscheduled" :key="u.section.id" class="en-chip">
            {{ u.section.name }}（{{ u.section.code }} · {{ u.section.classCode }} 班）
          </span>
        </div>
      </div>
      <section class="en-panel">
        <h2>正式已选</h2>
        <p v-if="!official.length">
          本学期暂无正式选课。<router-link :to="{ path: '/workspace', query: { termId } }"
            >查找教学班</router-link
          >
        </p>
        <article v-for="e in official" :key="e.section.id" class="en-record">
          <h3>
            {{ e.section.name }} <small>{{ e.section.code }} · {{ e.section.classCode }} 班</small>
          </h3>
          <p>
            {{ sourceLabel[e.section.source!] }} · {{ e.section.teacher }} ·
            {{ e.section.campus }} · {{ e.section.credits }} 学分
          </p>
          <p>{{ scheduleOf(e) }}</p>
          <div class="en-links">
            <router-link :to="{ path: '/workspace', query: { termId, code: e.section.code } }"
              >换班对比 / 查看同课其他教学班</router-link
            >
            <router-link :to="{ path: '/progress', query: { termId } }">查看培养归属</router-link>
          </div>
        </article>
      </section>
      <section class="en-panel">
        <h2>
          教学变更 <small>{{ notices.filter((n) => n.unread).length }} 条未读</small>
        </h2>
        <p v-if="noticeError" class="en-error" role="alert">{{ noticeError }}</p>
        <p v-if="!notices.length">本学期暂无已发布的教学变更。</p>
        <article v-for="n in notices" :key="n.id" class="en-record">
          <div class="en-row">
            <h3>{{ n.name }} · {{ noticeLabel[n.kind] }}</h3>
            <el-button v-if="n.unread" :disabled="marking.includes(n.id)" @click="read(n)">
              标为已读</el-button
            ><small v-else>已读</small>
          </div>
          <p>{{ weeksLabel(n.weeks) }} · {{ stamp(n.decidedAt) }}</p>
          <p>原安排 · {{ timeLabelOf(n.weekday, n.firstPeriod, n.lastPeriod) }} · {{ n.room }}</p>
          <p>
            {{
              n.kind === 'CANCEL'
                ? '生效安排 · 停课'
                : '生效安排 · ' +
                  timeLabelOf(
                    n.newWeekday ?? n.weekday,
                    n.newFirstPeriod ?? n.firstPeriod,
                    n.newLastPeriod ?? n.lastPeriod,
                  ) +
                  ' · ' +
                  (n.newRoom ?? n.room)
            }}
          </p>
          <p>原因 · {{ n.reason }}</p>
        </article>
      </section>
      <section class="en-panel">
        <h2>选退记录</h2>
        <p v-if="!history.length">本学期暂无选退操作记录。</p>
        <article v-for="event in history" :key="event.id" class="en-record">
          <strong
            >{{ actionLabel[event.action] }} · {{ event.name }} {{ event.classCode }} 班</strong
          >
          <p>{{ event.code }} · {{ stamp(event.occurredAt) }}</p>
          <p>{{ event.detail }}</p>
        </article>
      </section>
    </template>
  </div>
</template>
