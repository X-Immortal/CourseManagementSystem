<script setup lang="ts">
import {
  ElButton,
  ElCheckbox,
  ElDialog,
  ElInput,
  ElOption,
  ElPagination,
  ElSelect,
  ElTag,
} from 'element-plus';
import { computed, ref } from 'vue';
import { useEnrollment } from './useEnrollment';
import {
  PRIMARY_TABS,
  SORT_OPTIONS,
  SUB_TABS,
  days,
  reasonLabel,
  scheduleOf,
  sourceLabel,
  type Entry,
  type Search,
  type SectionTab,
} from './types';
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
  filterOptions,
  recommendations,
  tabCounts,
  subTabCounts,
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
  selectTab,
  selectSubTab,
  selectSort,
  jumpToGap,
  setPage,
  open,
  pick,
  submit,
  reconcile,
} = useEnrollment();
const recCollapsed = ref(false);
const activeSubTabs = computed(() => SUB_TABS[filters.tab] ?? []);
const hasSearchText = computed(() =>
  Boolean(filters.keyword || filters.code || filters.name || filters.teacher),
);
const otherTabMatches = computed(() => {
  if (!hasSearchText.value) return [];
  return PRIMARY_TABS.filter((t) => t.key !== filters.tab && (tabCounts.value[t.key] ?? 0) > 0).map(
    (t) => ({
      key: t.key as SectionTab,
      label: t.label,
      count: tabCounts.value[t.key] ?? 0,
    }),
  );
});
const more: {
  key: keyof Pick<Search, 'code' | 'name' | 'teacher'>;
  label: string;
}[] = [
  { key: 'code', label: '课程号' },
  { key: 'name', label: '课程名' },
  { key: 'teacher', label: '教师' },
];
const advancedCount = computed(
  () =>
    [
      ...more.map((field) => filters[field.key]),
      filters.campus,
      filters.department,
      filters.category,
      filters.categoryId,
      filters.week,
      filters.weekday,
      filters.period,
      filters.firstPeriod,
      filters.lastPeriod,
    ].filter(Boolean).length,
);
const gapName = computed(() => gaps.value.find((g) => String(g.id) === filters.categoryId)?.name);
function attributionText(e: Entry) {
  if (!e.attributions?.length) return '未匹配当前培养方案';
  return e.attributions
    .map(
      (a) =>
        `${a.categoryPath}（${a.matchSource === 'POOL' ? '课程池' : a.matchSource === 'RULE' ? '匹配规则' : '人工认定'}，认定 ${a.recognizedCredits ?? '—'} 学分${a.countsTowardTotal ? '' : '，仅满足条件'}）`,
    )
    .join('；');
}
function priorText(e: Entry) {
  return (e.priorStudies ?? [])
    .map((p) => `${p.termName}${p.passed ? '已通过' : '未通过'}`)
    .join('；');
}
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
      ><el-button :disabled="checking" @click="reconcile">
        {{ checking ? '核对中…' : '核对正式结果' }}
      </el-button>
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
    <section
      v-if="recommendations.gapShortcuts.length || recommendations.unavailableGaps.length"
      class="en-panel en-rec-bar"
      aria-label="本学期选课建议"
    >
      <div class="en-rec-bar-head">
        <div class="en-rec-bar-title">
          <h2>本学期选课建议</h2>
          <span class="en-muted">跨分类培养缺口直达 · 列表已按约束条件综合排序</span>
        </div>
        <el-button link size="small" @click="recCollapsed = !recCollapsed">
          {{ recCollapsed ? '展开建议' : '收起' }}
        </el-button>
      </div>
      <template v-if="!recCollapsed">
        <div v-if="recommendations.gapShortcuts.length" class="en-gap-pills">
          <button
            v-for="s in recommendations.gapShortcuts.slice(0, 4)"
            :key="`${s.tab}-${s.subTab ?? ''}-${s.categoryId ?? s.label}`"
            type="button"
            class="en-gap-pill"
            :class="{
              urgent: s.missingRequiredCount > 0,
              active:
                filters.tab === s.tab &&
                (!s.categoryId || filters.categoryId === String(s.categoryId)),
            }"
            @click="jumpToGap(s)"
          >
            <el-tag
              :type="s.missingRequiredCount > 0 ? 'danger' : 'warning'"
              size="small"
              effect="plain"
            >
              {{ PRIMARY_TABS.find((t) => t.key === s.tab)?.label ?? s.tab }}
            </el-tag>
            <strong>{{ s.label }}</strong>
            <span class="en-gap-detail">{{ s.detail }}</span>
          </button>
        </div>
        <div v-if="recommendations.unavailableGaps.length" class="en-rec-unavail">
          <strong>阻塞必选预警：</strong>
          <ul>
            <li v-for="u in recommendations.unavailableGaps.slice(0, 5)" :key="u.courseId">
              {{ u.name }}（{{ u.code }} · {{ u.categoryPath }}）— {{ u.reason }}
            </li>
          </ul>
        </div>
      </template>
    </section>
    <nav class="en-tabs-wrap" aria-label="课程分类导航">
      <div class="en-primary-tabs" role="tablist">
        <button
          v-for="t in PRIMARY_TABS"
          :key="t.key"
          type="button"
          role="tab"
          class="en-tab-btn"
          :class="{ active: filters.tab === t.key }"
          :aria-selected="filters.tab === t.key"
          @click="selectTab(t.key)"
        >
          <span>{{ t.label }}</span>
          <span v-if="tabCounts[t.key] !== undefined" class="en-tab-count">
            {{ tabCounts[t.key] }}
          </span>
        </button>
      </div>
      <div v-if="activeSubTabs.length" class="en-sub-tabs" role="tablist" aria-label="二级分类">
        <button
          v-for="st in activeSubTabs"
          :key="st.key"
          type="button"
          role="tab"
          class="en-subtab-btn"
          :class="{ active: filters.subTab === st.key }"
          :aria-selected="filters.subTab === st.key"
          @click="selectSubTab(st.key)"
        >
          <span>{{ st.label }}</span>
          <span v-if="subTabCounts[st.key] !== undefined" class="en-tab-count">
            {{ subTabCounts[st.key] }}
          </span>
        </button>
      </div>
    </nav>
    <form class="en-panel search-form" @submit.prevent="apply()">
      <div class="en-query">
        <div class="en-query-field">
          <span>查找教学班</span>
          <el-input
            v-model="filters.keyword"
            type="search"
            aria-label="查找教学班"
            placeholder="输入课程号或课程名称"
          />
        </div>
        <el-button type="primary" native-type="submit">查询</el-button>
        <el-button @click="apply(true)">清除条件</el-button>
      </div>
      <div class="en-options">
        <el-checkbox v-model="filters.hideFull" @change="apply()">隐藏已满</el-checkbox>
        <el-checkbox v-model="filters.hideConflict" @change="apply()">隐藏确定冲突</el-checkbox>
        <span v-if="filters.courseId"
          >已限定培养方案中的课程
          <el-button
            link
            type="primary"
            @click="
              filters.courseId = '';
              apply();
            "
          >
            移除
          </el-button></span
        >
      </div>
      <details class="en-advanced">
        <summary>
          更多筛选<span v-if="advancedCount"> · 已设 {{ advancedCount }} 项</span
          ><span v-if="gapName"> · {{ gapName }}</span>
        </summary>
        <div class="en-fields">
          <div v-for="field in more" :key="field.key" class="en-field">
            <span>{{ field.label }}</span>
            <el-input v-model="filters[field.key]" :placeholder="'全部' + field.label" />
          </div>
          <div class="en-field">
            <span>校区</span>
            <el-select v-model="filters.campus" aria-label="校区" filterable clearable>
              <el-option value="" label="全部校区" />
              <el-option v-for="v in filterOptions.campuses" :key="v" :value="v" :label="v" />
            </el-select>
          </div>
          <div class="en-field">
            <span>开课单位</span>
            <el-select v-model="filters.department" aria-label="开课单位" filterable clearable>
              <el-option value="" label="全部单位" />
              <el-option v-for="v in filterOptions.departments" :key="v" :value="v" :label="v" />
            </el-select>
          </div>
          <div class="en-field">
            <span>课程类别</span>
            <el-select v-model="filters.category" aria-label="课程类别" filterable clearable>
              <el-option value="" label="全部类别" />
              <el-option v-for="v in filterOptions.categories" :key="v" :value="v" :label="v" />
            </el-select>
          </div>
          <div class="en-field">
            <span>培养缺口</span>
            <el-select v-model="filters.categoryId" aria-label="培养缺口">
              <el-option value="" label="全部类别" />
              <el-option
                v-for="gap in gaps"
                :key="gap.id"
                :value="String(gap.id)"
                :label="gap.name"
              />
            </el-select>
          </div>
          <div class="en-field">
            <span>星期</span>
            <el-select v-model="filters.weekday" aria-label="星期">
              <el-option value="" label="全部星期" />
              <el-option v-for="(d, i) in days" :key="d" :value="String(i + 1)" :label="d" />
            </el-select>
          </div>
          <div class="en-field">
            <span>周次</span>
            <el-select v-model="filters.week" aria-label="周次">
              <el-option value="" label="全部周次" />
              <el-option
                v-for="w in term?.weekCount ?? 18"
                :key="w"
                :value="String(w)"
                :label="`第 ${w} 周`"
              />
            </el-select>
          </div>
          <div class="en-field">
            <span>节次</span>
            <el-select v-model="filters.period" aria-label="节次">
              <el-option value="" label="全部节次" />
              <el-option v-for="p in 12" :key="p" :value="String(p)" :label="`第 ${p} 节`" />
            </el-select>
          </div>
          <div class="en-field">
            <span>起始节次</span>
            <el-select v-model="filters.firstPeriod" aria-label="起始节次">
              <el-option value="" label="不限" />
              <el-option v-for="p in 12" :key="p" :value="String(p)" :label="`第 ${p} 节`" />
            </el-select>
          </div>
          <div class="en-field">
            <span>结束节次</span>
            <el-select v-model="filters.lastPeriod" aria-label="结束节次">
              <el-option value="" label="不限" />
              <el-option v-for="p in 12" :key="p" :value="String(p)" :label="`第 ${p} 节`" />
            </el-select>
          </div>
        </div>
      </details>
    </form>
    <p v-if="supportError" class="en-error" role="alert">
      培养缺口与正式课表加载失败。{{ supportError }} <el-button @click="support">重试</el-button>
    </p>
    <div class="en-row">
      <h2>
        候选教学班 <small v-if="!loading && !error">{{ total }} 个</small>
      </h2>
      <div class="en-list-controls">
        <label class="en-sort-control">
          <span class="en-muted">排序</span>
          <el-select
            :model-value="filters.sort"
            aria-label="排序方式"
            size="small"
            class="en-sort-select"
            @change="(val) => selectSort(val)"
          >
            <el-option
              v-for="opt in SORT_OPTIONS"
              :key="opt.value"
              :value="opt.value"
              :label="opt.label"
            />
          </el-select>
        </label>
        <el-button :disabled="selected.length < 2" @click="compare = true">
          比较教学班（{{ selected.length }}）
        </el-button>
      </div>
    </div>
    <div v-if="!loading && !error && otherTabMatches.length" class="en-cross-hint" role="status">
      <span>其他分类也有匹配：</span>
      <button
        v-for="m in otherTabMatches"
        :key="m.key"
        type="button"
        class="en-cross-link"
        @click="selectTab(m.key, true)"
      >
        {{ m.label }} ({{ m.count }})
      </button>
    </div>
    <div v-if="error" class="en-panel" role="alert">
      {{ error }} <el-button @click="search">重新查询</el-button>
    </div>
    <p v-else-if="loading" class="en-panel" role="status">正在查询教学班…</p>
    <div v-else-if="!items.length" class="en-panel">
      <h3>当前分类下没有匹配的教学班</h3>
      <el-button @click="apply(true)">清除筛选条件</el-button>
    </div>
    <template v-else>
      <article v-for="e in items" :key="e.section.id" class="en-card">
        <div class="card-heading">
          <div>
            <p class="en-kicker">
              {{ e.section.code }} · {{ e.section.classCode }} 班 · {{ e.section.category }}
            </p>
            <h3>
              <el-button link class="course-name" @click="open(e.section.id, 'detail')">
                {{ e.section.name }}
              </el-button>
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
        <p class="en-muted">培养归属 · {{ attributionText(e) }}</p>
        <p v-if="e.priorStudies?.length" class="en-muted">既往修读 · {{ priorText(e) }}</p>
        <p class="en-muted">考核 · {{ e.section.assessment || '待发布' }}</p>
        <RuleMessages :entry="e" />
        <div class="en-actions">
          <el-button @click="open(e.section.id, 'detail')">详情与课表预览</el-button>
          <el-checkbox
            :model-value="selected.some((v) => v.section.id === e.section.id)"
            @change="pick(e)"
            >加入比较</el-checkbox
          >
          <el-button
            type="primary"
            class="primary"
            :disabled="!!pending || !!blocks(e).length"
            @click="open(e.section.id, 'confirm')"
          >
            {{ e.section.source ? '退选' : '补选' }}
          </el-button>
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
          {{ supportError }} <el-button @click="support">重试课表</el-button>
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
        ><el-button @click="detail = null">返回列表</el-button>
        <el-button
          v-if="detail"
          type="primary"
          :disabled="!!pending || !!blocks(detail).length"
          @click="open(detail.section.id, 'confirm')"
        >
          {{ detail.section.source ? '退选' : '补选' }}
        </el-button></template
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
        ><el-button :disabled="working" @click="confirm = null">返回</el-button>
        <el-button
          v-if="confirm"
          type="primary"
          :disabled="working || !!pending || !!blocks(confirm).length"
          @click="submit"
        >
          {{ working ? '正在提交…' : confirm.section.source ? '确认退选' : '确认补选' }}
        </el-button></template
      >
    </el-dialog>
  </div>
</template>
