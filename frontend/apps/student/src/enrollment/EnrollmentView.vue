<script setup lang="ts">
import { computed } from 'vue';
import { ElDialog, ElPagination } from 'element-plus';
import { useEnrollment } from './useEnrollment';
import { days, reasonLabel, scheduleOf, sourceLabel, type Entry, type Search } from './types';
import ScheduleGrid from './ScheduleGrid.vue';
import RuleMessages from './RuleMessages.vue';
import SectionFacts from './SectionFacts.vue';
import './enrollment.css';
const {
  term,
  termId,
  filters,
  items,
  official,
  gaps,
  page,
  size,
  total,
  error,
  supportError,
  loading,
  supportLoading,
  selected,
  detail,
  confirm,
  compare,
  notice,
  actionError,
  rejected,
  working,
  checking,
  pending,
  search,
  support,
  apply,
  setPage,
  open,
  pick,
  submit,
  reconcile,
} = useEnrollment();
const more: {
  key: keyof Pick<Search, 'code' | 'name' | 'teacher' | 'campus' | 'department' | 'category'>;
  label: string;
}[] = [
  { key: 'code', label: '课程号' },
  { key: 'name', label: '课程名' },
  { key: 'teacher', label: '教师' },
  { key: 'campus', label: '校区' },
  { key: 'department', label: '开课单位' },
  { key: 'category', label: '课程类别' },
];
const advancedCount = computed(
  () =>
    [
      ...more.map((field) => filters[field.key]),
      filters.categoryId,
      filters.weekday,
      filters.period,
    ].filter(Boolean).length,
);
const gapName = computed(() => gaps.value.find((g) => String(g.id) === filters.categoryId)?.name);
function blocks(e: Entry) {
  return e.section.source ? e.check.dropBlocks : e.check.addBlocks;
}
const detailVisible = computed({
  get: () => detail.value !== null,
  set: (v: boolean) => {
    if (!v) detail.value = null;
  },
});
const confirmVisible = computed({
  get: () => confirm.value !== null,
  set: (v: boolean) => {
    if (!v && !working.value) confirm.value = null;
  },
});
</script>
<template>
  <div class="en-work">
    <div class="en-row">
      <h1>选课工作区</h1>
      <router-link :to="{ path: '/timetable', query: { termId } }">查看正式课表 →</router-link>
    </div>
    <div v-if="pending && !working" class="en-banner" role="alert">
      <strong>待核对 · {{ pending.name }}</strong>
      <span>{{ pending.active ? '补选' : '退选' }}提交结果待核对</span
      ><button :disabled="checking" @click="reconcile">
        {{ checking ? '核对中…' : '核对正式结果' }}
      </button>
    </div>
    <div v-if="actionError" class="en-error" role="alert">
      {{ actionError }}
      <ul v-if="rejected.length">
        <li v-for="r in rejected" :key="r.kind" :data-reason="r.kind">
          {{ reasonLabel[r.kind] }} · {{ r.message }}
        </li>
      </ul>
    </div>
    <p v-if="notice" class="en-success" role="status">{{ notice }}</p>
    <form class="en-panel search-form" @submit.prevent="apply()">
      <div class="en-query">
        <label
          >查找教学班<input
            v-model="filters.keyword"
            type="search"
            placeholder="输入课程号或课程名称"
        /></label>
        <button class="primary" type="submit">查询</button
        ><button type="button" @click="apply(true)">清除条件</button>
      </div>
      <div class="en-options">
        <label
          ><input v-model="filters.hideFull" type="checkbox" @change="apply()" />隐藏已满</label
        >
        <label
          ><input
            v-model="filters.hideConflict"
            type="checkbox"
            @change="apply()"
          />隐藏确定冲突</label
        >
        <span v-if="filters.courseId"
          >已限定培养方案中的课程
          <button
            class="link"
            type="button"
            @click="
              filters.courseId = '';
              apply();
            "
          >
            移除
          </button></span
        >
      </div>
      <details class="en-advanced">
        <summary>
          更多筛选<span v-if="advancedCount"> · 已设 {{ advancedCount }} 项</span
          ><span v-if="gapName"> · {{ gapName }}</span>
        </summary>
        <div class="en-fields">
          <label v-for="field in more" :key="field.key"
            >{{ field.label
            }}<input v-model="filters[field.key]" :placeholder="'全部' + field.label"
          /></label>
          <label
            >培养缺口<select v-model="filters.categoryId">
              <option value="">全部类别</option>
              <option v-for="gap in gaps" :key="gap.id" :value="String(gap.id)">
                {{ gap.name }}
              </option>
            </select></label
          >
          <label
            >星期<select v-model="filters.weekday">
              <option value="">全部星期</option>
              <option v-for="(d, i) in days" :key="d" :value="String(i + 1)">{{ d }}</option>
            </select></label
          >
          <label
            >节次<select v-model="filters.period">
              <option value="">全部节次</option>
              <option v-for="p in 12" :key="p" :value="String(p)">第 {{ p }} 节</option>
            </select></label
          >
        </div>
      </details>
    </form>
    <p v-if="supportError" class="en-error" role="alert">
      培养缺口与正式课表加载失败。{{ supportError }} <button @click="support">重试</button>
    </p>
    <div class="en-row">
      <h2>
        候选教学班 <small v-if="!loading && !error">{{ total }} 个</small>
      </h2>
      <button :disabled="selected.length < 2" @click="compare = true">
        比较教学班（{{ selected.length }}）
      </button>
    </div>
    <div v-if="error" class="en-panel" role="alert">
      {{ error }} <button @click="search">重新查询</button>
    </div>
    <p v-else-if="loading" class="en-panel" role="status">正在查询教学班…</p>
    <div v-else-if="!items.length" class="en-panel">
      <h3>没有匹配的教学班</h3>
      <button @click="apply(true)">清除条件并查看全部</button>
    </div>
    <template v-else>
      <article v-for="e in items" :key="e.section.id" class="en-card">
        <div class="card-heading">
          <div>
            <p class="en-kicker">
              {{ e.section.code }} · {{ e.section.classCode }} 班 · {{ e.section.category }}
            </p>
            <h3>
              <button class="course-name" @click="open(e.section.id, 'detail')">
                {{ e.section.name }}
              </button>
            </h3>
          </div>
          <strong :class="{ blocked: e.section.occupied >= e.section.capacity }"
            >余 {{ e.section.capacity - e.section.occupied }} 席
            <small>/ {{ e.section.capacity }}</small></strong
          >
        </div>
        <p>
          {{ e.section.teacher }} · {{ e.section.department }} · {{ e.section.campus }} ·
          {{ e.section.credits }} 学分<span v-if="e.section.source">
            · 已选（{{ sourceLabel[e.section.source] }}）</span
          >
        </p>
        <p>{{ scheduleOf(e) }}</p>
        <p class="en-muted">考核 · {{ e.section.assessment || '待发布' }}</p>
        <RuleMessages :entry="e" />
        <div class="en-actions">
          <button @click="open(e.section.id, 'detail')">详情与课表预览</button>
          <label
            ><input
              type="checkbox"
              :checked="selected.some((v) => v.section.id === e.section.id)"
              @change="pick(e)"
            />加入比较</label
          >
          <button
            class="primary"
            :disabled="!!pending || !!blocks(e).length"
            @click="open(e.section.id, 'confirm')"
          >
            {{ e.section.source ? '退选' : '补选' }}
          </button>
        </div>
      </article>
      <el-pagination
        v-if="total > size"
        layout="prev, pager, next"
        :current-page="page"
        :total="total"
        :page-size="size"
        @current-change="setPage"
      />
    </template>
    <el-dialog
      v-model="detailVisible"
      title="教学班详情与预览"
      width="min(1080px, 96vw)"
      destroy-on-close
      class="en-dialog"
      align-center
    >
      <template v-if="detail"
        ><SectionFacts :entry="detail" :term-name="term?.name" full />
        <p v-if="supportLoading">正在读取正式课表…</p>
        <p v-else-if="supportError" class="en-error">
          {{ supportError }} <button @click="support">重试课表</button>
        </p>
        <ScheduleGrid
          v-else
          :official="official"
          :candidate="detail"
          :term-id="termId"
          :week-count="term?.weekCount ?? 1"
        />
      </template>
      <template #footer
        ><button @click="detail = null">返回列表</button>
        <button
          v-if="detail"
          class="primary"
          :disabled="!!pending || !!blocks(detail).length"
          @click="open(detail.section.id, 'confirm')"
        >
          {{ detail.section.source ? '退选' : '补选' }}
        </button></template
      >
    </el-dialog>
    <el-dialog
      v-model="compare"
      title="教学班比较"
      width="min(1040px, 96vw)"
      class="en-dialog"
      align-center
    >
      <div class="compare-list">
        <section v-for="e in selected" :key="e.section.id">
          <SectionFacts :entry="e" :term-name="term?.name" full />
        </section>
      </div>
    </el-dialog>
    <el-dialog
      v-model="confirmVisible"
      :title="confirm?.section.source ? '确认退选' : '确认补选'"
      width="min(600px, 94vw)"
      :close-on-click-modal="!working"
      :close-on-press-escape="!working"
      :show-close="!working"
      class="en-dialog"
      align-center
    >
      <SectionFacts v-if="confirm" :entry="confirm" :term-name="term?.name" />
      <template #footer
        ><button :disabled="working" @click="confirm = null">返回</button>
        <button
          v-if="confirm"
          class="primary"
          :disabled="working || !!pending || !!blocks(confirm).length"
          @click="submit"
        >
          {{ working ? '正在提交…' : confirm.section.source ? '确认退选' : '确认补选' }}
        </button></template
      >
    </el-dialog>
  </div>
</template>
