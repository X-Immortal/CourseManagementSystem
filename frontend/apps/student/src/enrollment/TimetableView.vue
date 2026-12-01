<script setup lang="ts">
import { ElButton } from 'element-plus';
import { computed } from 'vue';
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
        {{ term.name }} · 已选 {{ official.length }} 个教学班 · {{ credits }} 学分
      </p>
      <div class="en-panel">
        <ScheduleGrid
          :official="official"
          :notices="notices"
          :term-id="termId"
          :week-count="term.weekCount"
        />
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
          <router-link :to="{ path: '/workspace', query: { termId, code: e.section.code } }"
            >查看教学班与选退资格</router-link
          >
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
