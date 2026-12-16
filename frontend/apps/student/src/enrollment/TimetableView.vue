<script setup lang="ts">
import { ElButton, ElTabPane, ElTabs, ElTag } from 'element-plus';
import { computed, onMounted, onUnmounted, ref } from 'vue';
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

const activeTab = ref<'official' | 'notices' | 'history'>('official');
const credits = computed(() => official.value.reduce((sum, e) => sum + e.section.credits, 0));
const unscheduled = computed(() => official.value.filter((e) => e.section.timeKind !== 'FIXED'));
const unreadCount = computed(() => notices.value.filter((n) => n.unread).length);

const currentWeekInfo = computed(() => {
  const t = term.value;
  if (!t?.startsOn) return { inTerm: false, label: '整学期概览' };
  const start = new Date(`${t.startsOn}T00:00:00`);
  if (Number.isNaN(start.getTime())) return { inTerm: false, label: '整学期概览' };
  const diffDays = Math.floor((Date.now() - start.getTime()) / 86_400_000);
  const week = Math.floor(diffDays / 7) + 1;
  if (week >= 1 && week <= t.weekCount) {
    return { inTerm: true, label: `第 ${week} 教学周` };
  }
  return { inTerm: false, label: '当前不在教学周内' };
});

function onSynced() {
  void load();
}
onMounted(() => window.addEventListener('cms:school-sync-updated', onSynced));
onUnmounted(() => window.removeEventListener('cms:school-sync-updated', onSynced));
</script>

<template>
  <div class="en-work tt-page">
    <h1 class="sr-only">我的课表</h1>

    <p v-if="loading" class="en-panel en-loading-box" role="status">正在读取正式课表…</p>
    <div v-else-if="error" class="en-panel en-empty-box" role="alert">
      <span>{{ error }}</span>
      <el-button size="small" @click="load">重新加载</el-button>
    </div>

    <template v-else-if="term">
      <div class="tt-summary-bar">
        <div class="tt-summary-left">
          <strong>{{ term.name }}</strong>
          <span class="tt-dot">·</span>
          <span>{{ currentWeekInfo.label }}</span>
          <span class="tt-dot">·</span>
          <span class="cms-tabular">已选 {{ official.length }} 门 · {{ credits }} 学分</span>
        </div>
        <div class="tt-summary-right">
          <button
            v-if="unreadCount"
            type="button"
            class="tt-unread-pill"
            @click="activeTab = 'notices'"
          >
            {{ unreadCount }} 条未读变更
          </button>
          <el-button size="small" :disabled="loading" @click="load">刷新</el-button>
        </div>
      </div>

      <div class="en-panel tt-grid-panel">
        <ScheduleGrid
          :official="official"
          :notices="notices"
          :term-id="termId"
          :week-count="term.weekCount"
        />
        <div v-if="unscheduled.length" class="en-unscheduled">
          <strong>无固定上课时间：</strong>
          <span v-for="u in unscheduled" :key="u.section.id" class="en-chip">
            {{ u.section.name }}（{{ u.section.code }} · {{ u.section.classCode }}班）
          </span>
        </div>
      </div>

      <section class="en-panel tt-tabs-panel">
        <el-tabs v-model="activeTab">
          <el-tab-pane name="official" :label="`正式已选 (${official.length})`">
            <p v-if="!official.length" class="en-muted">
              本学期暂无正式选课。
              <router-link :to="{ path: '/workspace', query: { termId } }">去选课 →</router-link>
            </p>
            <div v-else class="tt-list">
              <article v-for="e in official" :key="e.section.id" class="tt-item">
                <div class="tt-item-head">
                  <div class="tt-item-title">
                    <h3>{{ e.section.name }}</h3>
                    <span class="en-code cms-mono"
                      >{{ e.section.code }} · {{ e.section.classCode }}班</span
                    >
                    <el-tag size="small" effect="plain" type="success">{{
                      sourceLabel[e.section.source!]
                    }}</el-tag>
                  </div>
                  <div class="tt-item-links">
                    <router-link
                      :to="{ path: '/workspace', query: { termId, code: e.section.code } }"
                      >同课换班</router-link
                    >
                    <router-link :to="{ path: '/progress', query: { termId } }"
                      >培养归属</router-link
                    >
                  </div>
                </div>
                <p class="tt-item-meta">
                  {{ e.section.teacher }} · {{ e.section.campus }} ·
                  <span class="cms-tabular">{{ e.section.credits }} 学分</span> ·
                  {{ scheduleOf(e) }}
                </p>
              </article>
            </div>
          </el-tab-pane>

          <el-tab-pane
            name="notices"
            :label="unreadCount ? `教学变更 (${unreadCount} 未读)` : `教学变更 (${notices.length})`"
          >
            <p v-if="noticeError" class="en-error" role="alert">{{ noticeError }}</p>
            <p v-if="!notices.length" class="en-muted">本学期暂无已发布的教学变更。</p>
            <div v-else class="tt-list">
              <article v-for="n in notices" :key="n.id" class="tt-item">
                <div class="tt-item-head">
                  <div class="tt-item-title">
                    <h3>{{ n.name }}</h3>
                    <el-tag
                      size="small"
                      :type="n.kind === 'CANCEL' ? 'danger' : 'warning'"
                      effect="plain"
                      >{{ noticeLabel[n.kind] }}</el-tag
                    >
                    <span class="en-muted"
                      >{{ weeksLabel(n.weeks) }} · {{ stamp(n.decidedAt) }}</span
                    >
                  </div>
                  <el-button
                    v-if="n.unread"
                    size="small"
                    :disabled="marking.includes(n.id)"
                    @click="read(n)"
                  >
                    标为已读
                  </el-button>
                  <small v-else class="en-muted">已读</small>
                </div>
                <p class="tt-item-meta">
                  原：{{ timeLabelOf(n.weekday, n.firstPeriod, n.lastPeriod) }} {{ n.room }} → 现：
                  {{
                    n.kind === 'CANCEL'
                      ? '停课'
                      : timeLabelOf(
                          n.newWeekday ?? n.weekday,
                          n.newFirstPeriod ?? n.firstPeriod,
                          n.newLastPeriod ?? n.lastPeriod,
                        ) +
                        ' ' +
                        (n.newRoom ?? n.room)
                  }}
                  <span v-if="n.reason" class="en-muted">（{{ n.reason }}）</span>
                </p>
              </article>
            </div>
          </el-tab-pane>

          <el-tab-pane name="history" :label="`选退记录 (${history.length})`">
            <p v-if="!history.length" class="en-muted">本学期暂无选退操作记录。</p>
            <div v-else class="tt-list">
              <article v-for="event in history" :key="event.id" class="tt-item">
                <div class="tt-item-head">
                  <div class="tt-item-title">
                    <strong
                      >{{ actionLabel[event.action] }} · {{ event.name }}
                      {{ event.classCode }}班</strong
                    >
                    <span class="en-code cms-mono">{{ event.code }}</span>
                  </div>
                  <span class="en-muted cms-tabular">{{ stamp(event.occurredAt) }}</span>
                </div>
                <p v-if="event.detail" class="tt-item-meta">{{ event.detail }}</p>
              </article>
            </div>
          </el-tab-pane>
        </el-tabs>
      </section>
    </template>
  </div>
</template>

<style scoped>
.tt-summary-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 10px;
  padding: 8px 14px;
  border-radius: 8px;
  border: 1px solid var(--cms-border-color);
  background: var(--cms-bg-surface);
  font-size: 13px;
}
.tt-summary-left,
.tt-summary-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.tt-dot {
  color: var(--cms-border-strong);
}
.tt-unread-pill {
  padding: 2px 9px;
  border-radius: 999px;
  border: 1px solid rgba(156, 56, 48, 0.35);
  background: var(--cms-danger-bg);
  color: var(--cms-danger);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}
.tt-grid-panel {
  padding: 12px 16px;
}
.tt-grid-panel :deep(.en-grid) {
  margin-top: 0;
}
.tt-tabs-panel {
  padding: 8px 16px 14px;
}
.tt-list {
  display: grid;
}
.tt-item {
  padding: 10px 0;
  border-bottom: 1px solid var(--cms-border-subtle);
}
.tt-item:last-child {
  border-bottom: 0;
  padding-bottom: 0;
}
.tt-item-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}
.tt-item-title {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 6px 8px;
}
.tt-item-title h3 {
  font-size: 14.5px;
  margin: 0;
}
.tt-item-links {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12.5px;
}
.tt-item-meta {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--cms-text-secondary);
}
</style>
