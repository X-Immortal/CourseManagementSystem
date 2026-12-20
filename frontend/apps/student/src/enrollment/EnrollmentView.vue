<script setup lang="ts">
import {
  ElButton,
  ElCheckbox,
  ElDialog,
  ElInput,
  ElOption,
  ElPagination,
  ElPopover,
  ElSelect,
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
import MiniTimetable from './MiniTimetable.vue';
import CompareDialog from './CompareDialog.vue';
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
const filterOpen = ref(false);
const hovered = ref<Entry | null>(null);
const activeSlotText = computed(() => {
  const wd = Number(filters.weekday);
  const p = Number(filters.period);
  if (!Number.isInteger(wd) || wd < 1 || wd > 7 || !Number.isInteger(p) || p < 1 || p > 12) {
    return '';
  }
  return `${days[wd - 1]} 第 ${p} 节`;
});
function pickSlot(weekday: number, period: number) {
  const wd = String(weekday);
  const p = String(period);
  if (filters.weekday === wd && filters.period === p) {
    filters.weekday = '';
    filters.period = '';
  } else {
    filters.weekday = wd;
    filters.period = p;
    filters.firstPeriod = '';
    filters.lastPeriod = '';
    filters.hideConflict = true;
  }
  void apply();
}
function clearSlotFilter() {
  filters.weekday = '';
  filters.period = '';
  void apply();
}
function removeFromCompare(sectionId: number) {
  selected.value = selected.value.filter((item) => item.section.id !== sectionId);
  if (selected.value.length < 2) compare.value = false;
}
function openDetailFromCompare(sectionId: number) {
  compare.value = false;
  void open(sectionId, 'detail');
}
function openActionFromCompare(sectionId: number) {
  compare.value = false;
  void open(sectionId, 'confirm');
}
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
function shortAttribution(e: Entry) {
  if (!e.attributions?.length) return '未匹配当前培养方案';
  return e.attributions
    .map((a) => {
      const parts = a.categoryPath.split(' / ');
      return parts[parts.length - 1] || a.categoryPath;
    })
    .join(' / ');
}
function priorText(e: Entry) {
  return (e.priorStudies ?? [])
    .map((p) => `${p.termName}${p.passed ? '已通过' : '未通过'}`)
    .join('；');
}
function blocks(e: Entry) {
  return e.section.source ? e.check.dropBlocks : e.check.addBlocks;
}
function applyAndCloseFilter() {
  filterOpen.value = false;
  void apply();
}
function clearAllFilters() {
  filterOpen.value = false;
  void apply(true);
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
    <h1 class="sr-only">选课工作区</h1>

    <div v-if="pending && !working" class="en-banner" role="alert">
      <strong>待核对 · {{ pending.name }}</strong>
      <span>{{ pending.active ? '补选' : '退选' }}提交结果待核对</span>
      <el-button size="small" :disabled="checking" @click="reconcile">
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
    <p v-if="supportError" class="en-error" role="alert">
      培养缺口与正式课表加载失败。{{ supportError }}
      <el-button size="small" @click="support">重试</el-button>
    </p>

    <div
      v-if="recommendations.gapShortcuts.length || recommendations.unavailableGaps.length"
      class="en-gap-strip"
      aria-label="本学期选课建议"
    >
      <span class="en-gap-label">缺口直达</span>
      <div class="en-gap-pills">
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
          <span class="en-gap-tab">{{
            PRIMARY_TABS.find((t) => t.key === s.tab)?.label ?? s.tab
          }}</span>
          <strong>{{ s.label }}</strong>
          <span class="en-gap-detail">{{ s.detail }}</span>
        </button>
      </div>
      <el-popover
        v-if="recommendations.unavailableGaps.length"
        placement="bottom-end"
        :width="360"
        trigger="click"
      >
        <template #reference>
          <button type="button" class="en-unavail-trigger">
            阻塞必选 {{ recommendations.unavailableGaps.length }}
          </button>
        </template>
        <div class="en-unavail-pop">
          <strong>本学期暂不可直选的必选课</strong>
          <ul>
            <li v-for="u in recommendations.unavailableGaps.slice(0, 6)" :key="u.courseId">
              <strong>{{ u.name }}</strong>
              <span class="en-muted">（{{ u.code }} · {{ u.categoryPath }}）</span>
              <div>{{ u.reason }}</div>
            </li>
          </ul>
        </div>
      </el-popover>
    </div>

    <section class="en-toolbar" aria-label="分类与筛选工具栏">
      <div class="en-toolbar-top">
        <nav class="en-primary-tabs" role="tablist" aria-label="课程分类导航">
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
            <span v-if="tabCounts[t.key] !== undefined" class="en-tab-count cms-tabular">
              {{ tabCounts[t.key] }}
            </span>
          </button>
        </nav>

        <form class="en-inline-search" @submit.prevent="apply()">
          <el-input
            v-model="filters.keyword"
            type="search"
            size="small"
            clearable
            class="en-search-input"
            aria-label="查找教学班"
            placeholder="搜索课程号、课名或教师"
            @clear="apply()"
          />
          <el-button size="small" type="primary" native-type="submit">查询</el-button>
          <el-popover
            v-model:visible="filterOpen"
            placement="bottom-end"
            :width="520"
            trigger="click"
          >
            <template #reference>
              <el-button size="small" :type="advancedCount ? 'primary' : 'default'" plain>
                筛选<template v-if="advancedCount"> ({{ advancedCount }})</template>
              </el-button>
            </template>
            <div class="en-filter-pop">
              <div class="en-fields">
                <div v-for="field in more" :key="field.key" class="en-field">
                  <span>{{ field.label }}</span>
                  <el-input
                    v-model="filters[field.key]"
                    size="small"
                    :placeholder="'全部' + field.label"
                  />
                </div>
                <div class="en-field">
                  <span>校区</span>
                  <el-select
                    v-model="filters.campus"
                    size="small"
                    aria-label="校区"
                    filterable
                    clearable
                  >
                    <el-option value="" label="全部校区" />
                    <el-option v-for="v in filterOptions.campuses" :key="v" :value="v" :label="v" />
                  </el-select>
                </div>
                <div class="en-field">
                  <span>开课单位</span>
                  <el-select
                    v-model="filters.department"
                    size="small"
                    aria-label="开课单位"
                    filterable
                    clearable
                  >
                    <el-option value="" label="全部单位" />
                    <el-option
                      v-for="v in filterOptions.departments"
                      :key="v"
                      :value="v"
                      :label="v"
                    />
                  </el-select>
                </div>
                <div class="en-field">
                  <span>课程类别</span>
                  <el-select
                    v-model="filters.category"
                    size="small"
                    aria-label="课程类别"
                    filterable
                    clearable
                  >
                    <el-option value="" label="全部类别" />
                    <el-option
                      v-for="v in filterOptions.categories"
                      :key="v"
                      :value="v"
                      :label="v"
                    />
                  </el-select>
                </div>
                <div class="en-field">
                  <span>培养缺口</span>
                  <el-select v-model="filters.categoryId" size="small" aria-label="培养缺口">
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
                  <el-select v-model="filters.weekday" size="small" aria-label="星期">
                    <el-option value="" label="全部星期" />
                    <el-option v-for="(d, i) in days" :key="d" :value="String(i + 1)" :label="d" />
                  </el-select>
                </div>
                <div class="en-field">
                  <span>周次</span>
                  <el-select v-model="filters.week" size="small" aria-label="周次">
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
                  <el-select v-model="filters.period" size="small" aria-label="节次">
                    <el-option value="" label="全部节次" />
                    <el-option v-for="p in 12" :key="p" :value="String(p)" :label="`第 ${p} 节`" />
                  </el-select>
                </div>
                <div class="en-field">
                  <span>起始节次</span>
                  <el-select v-model="filters.firstPeriod" size="small" aria-label="起始节次">
                    <el-option value="" label="不限" />
                    <el-option v-for="p in 12" :key="p" :value="String(p)" :label="`第 ${p} 节`" />
                  </el-select>
                </div>
                <div class="en-field">
                  <span>结束节次</span>
                  <el-select v-model="filters.lastPeriod" size="small" aria-label="结束节次">
                    <el-option value="" label="不限" />
                    <el-option v-for="p in 12" :key="p" :value="String(p)" :label="`第 ${p} 节`" />
                  </el-select>
                </div>
              </div>
              <div class="en-filter-pop-foot">
                <el-button size="small" @click="clearAllFilters">清除条件</el-button>
                <el-button size="small" type="primary" @click="applyAndCloseFilter"
                  >应用筛选</el-button
                >
              </div>
            </div>
          </el-popover>
        </form>
      </div>

      <div class="en-toolbar-sub">
        <div class="en-toolbar-sub-left">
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
              <span v-if="subTabCounts[st.key] !== undefined" class="en-tab-count cms-tabular">
                {{ subTabCounts[st.key] }}
              </span>
            </button>
          </div>
          <span v-if="gapName" class="en-active-chip">
            缺口：{{ gapName }}
            <button
              type="button"
              @click="
                filters.categoryId = '';
                apply();
              "
            >
              ×
            </button>
          </span>
          <span v-if="activeSlotText" class="en-active-chip">
            空位：{{ activeSlotText }}
            <button type="button" aria-label="清除空位筛选" @click="clearSlotFilter">×</button>
          </span>
          <span v-if="filters.courseId" class="en-active-chip">
            已限定方案课程
            <button
              type="button"
              @click="
                filters.courseId = '';
                apply();
              "
            >
              ×
            </button>
          </span>
          <button
            v-if="hasSearchText || advancedCount || filters.hideFull || filters.hideConflict"
            type="button"
            class="en-reset-link"
            @click="clearAllFilters"
          >
            重置
          </button>
        </div>

        <div class="en-toolbar-sub-right">
          <el-checkbox v-model="filters.hideFull" size="small" @change="apply()"
            >隐藏已满</el-checkbox
          >
          <el-checkbox v-model="filters.hideConflict" size="small" @change="apply()"
            >隐藏确定冲突</el-checkbox
          >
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
        </div>
      </div>
    </section>

    <div class="en-workspace-body with-side">
      <div class="en-list-col">
        <div
          v-if="!loading && !error && otherTabMatches.length"
          class="en-cross-hint"
          role="status"
        >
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
          {{ error }} <el-button size="small" @click="search">重新查询</el-button>
        </div>
        <p v-else-if="loading" class="en-panel en-loading-box" role="status">正在查询教学班…</p>
        <div v-else-if="!items.length" class="en-panel en-empty-box">
          <p>当前条件下没有匹配的教学班</p>
          <el-button size="small" @click="clearAllFilters">清除筛选条件</el-button>
        </div>

        <div v-else class="en-list-sheet">
          <div class="en-list-meta">
            <div class="en-list-meta-left cms-tabular">
              <span>共 {{ total }} 个教学班</span>
              <span v-if="total > size" class="en-muted">
                · 第 {{ page }} / {{ Math.ceil(total / size) }} 页
              </span>
            </div>
            <div class="en-list-meta-right">
              <el-button v-if="selected.length" size="small" link @click="selected = []">
                清空已选
              </el-button>
              <el-button
                size="small"
                :type="selected.length >= 2 ? 'primary' : 'default'"
                plain
                :disabled="selected.length < 2"
                @click="compare = true"
              >
                比较 ({{ selected.length }})
              </el-button>
            </div>
          </div>

          <article
            v-for="e in items"
            :key="e.section.id"
            class="en-card"
            :class="{
              enrolled: !!e.section.source,
              hovered: hovered?.section.id === e.section.id,
            }"
            @mouseenter="hovered = e"
            @mouseleave="if (hovered?.section.id === e.section.id) hovered = null;"
          >
            <div class="en-card-top">
              <div class="en-card-title-group">
                <el-button link class="course-name" @click="open(e.section.id, 'detail')">
                  {{ e.section.name }}
                </el-button>
                <span class="en-code cms-mono"
                  >{{ e.section.code }} · {{ e.section.classCode }}班</span
                >
                <span class="en-cat-tag">{{ e.section.category }}</span>
                <span v-if="e.section.source" class="en-enrolled-pill">
                  已选·{{ sourceLabel[e.section.source] }}
                </span>
              </div>
              <strong
                class="en-seats cms-tabular"
                :class="{ blocked: e.section.occupied >= e.section.capacity }"
              >
                余 {{ e.section.capacity - e.section.occupied }}
                <small>/ {{ e.section.capacity }}</small>
              </strong>
            </div>

            <div class="en-card-facts">
              <span>{{ e.section.teacher }}</span>
              <span class="en-sep">·</span>
              <span>{{ e.section.campus }}</span>
              <span class="en-sep">·</span>
              <span class="cms-tabular">{{ e.section.credits }} 学分</span>
              <span class="en-sep">·</span>
              <span class="en-schedule-text">{{ scheduleOf(e) }}</span>
            </div>

            <RuleMessages :entry="e" compact />

            <div class="en-card-foot">
              <div class="en-card-badges">
                <span class="en-attr-chip" :class="{ unmatched: !e.attributions?.length }">
                  培养归属 · {{ shortAttribution(e) }}
                </span>
                <span v-if="e.priorStudies?.length" class="en-prior-chip">
                  既往 · {{ priorText(e) }}
                </span>
              </div>
              <div class="en-card-ops">
                <el-checkbox
                  size="small"
                  :model-value="selected.some((v) => v.section.id === e.section.id)"
                  @change="pick(e)"
                  >比较</el-checkbox
                >
                <el-button
                  size="small"
                  plain
                  aria-label="详情与课表预览"
                  @click="open(e.section.id, 'detail')"
                >
                  详情
                </el-button>
                <el-button
                  size="small"
                  :type="e.section.source ? 'default' : 'primary'"
                  :disabled="!!pending || !!blocks(e).length"
                  @click="open(e.section.id, 'confirm')"
                >
                  {{ e.section.source ? '退选' : '补选' }}
                </el-button>
              </div>
            </div>
          </article>
        </div>

        <div v-if="!loading && !error && total > size" class="en-pager-wrap">
          <el-pagination
            layout="prev, pager, next"
            :current-page="page"
            :total="total"
            :page-size="size"
            @current-change="setPage"
          />
        </div>
      </div>

      <div class="en-side-col">
        <MiniTimetable
          :official="official"
          :hovered="hovered"
          :term-id="termId"
          :disabled="!!pending"
          :active-weekday="filters.weekday"
          :active-period="filters.period"
          @drop="open($event, 'confirm')"
          @pick-slot="pickSlot"
        />
      </div>
    </div>

    <el-dialog
      v-model="detailVisible"
      title="教学班详情与预览"
      width="min(1080px, 96vw)"
      destroy-on-close
      class="en-dialog"
      align-center
    >
      <template v-if="detail">
        <SectionFacts :entry="detail" :term-name="term?.name" full />
        <p v-if="supportLoading">正在读取正式课表…</p>
        <p v-else-if="supportError" class="en-error">
          {{ supportError }} <el-button size="small" @click="support">重试课表</el-button>
        </p>
        <ScheduleGrid
          v-else
          :official="official"
          :candidate="detail"
          :term-id="termId"
          :week-count="term?.weekCount ?? 1"
        />
      </template>
      <template #footer>
        <el-button @click="detail = null">返回列表</el-button>
        <el-button
          v-if="detail"
          type="primary"
          :disabled="!!pending || !!blocks(detail).length"
          @click="open(detail.section.id, 'confirm')"
        >
          {{ detail.section.source ? '退选' : '补选' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="compare"
      title="教学班横向比较"
      width="min(1120px, 96vw)"
      class="en-dialog"
      align-center
    >
      <CompareDialog
        v-if="selected.length"
        :entries="selected"
        :official="official"
        :term-name="term?.name"
        :disabled="!!pending"
        @remove="removeFromCompare"
        @detail="openDetailFromCompare"
        @action="openActionFromCompare"
      />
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
      <p v-if="confirm?.section.source" class="en-confirm-lead">
        确定要退选 <strong>{{ confirm.section.name }}</strong>（{{ confirm.section.code }} ·
        {{ confirm.section.classCode }}班）吗？
      </p>
      <SectionFacts v-if="confirm" :entry="confirm" :term-name="term?.name" />
      <template #footer>
        <el-button :disabled="working" @click="confirm = null">取消</el-button>
        <el-button
          v-if="confirm"
          :type="confirm.section.source ? 'danger' : 'primary'"
          :disabled="working || !!pending || !!blocks(confirm).length"
          @click="submit"
        >
          {{ working ? '正在提交…' : confirm.section.source ? '确认退选' : '确认补选' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
