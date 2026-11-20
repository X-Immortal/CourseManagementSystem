<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import ActionStatus from './components/ActionStatus.vue';
import CandidatePanel from './components/CandidatePanel.vue';
import ConfirmActionDialog from './components/ConfirmActionDialog.vue';
import OverlayTimetable from './components/OverlayTimetable.vue';
import SectionDetailDrawer from './components/SectionDetailDrawer.vue';
import SectionSchedule from './components/SectionSchedule.vue';
import TermBar from './components/TermBar.vue';
import {
  clearFilter,
  describeConditions,
  distinctValues,
  emptyFilters,
  filtersToQuery,
  LIST_QUERY_KEYS,
  matchesEntry,
  readFilters,
  readPage,
  readPreview,
  type FilterState,
} from './filters';
import { weekdayLabel } from './schedule';
import type { EnrollmentAction, Entry } from './types';
import { useEnrollmentWorkspace } from './useEnrollmentWorkspace';

const route = useRoute();
const router = useRouter();
const {
  terms,
  termsError,
  termId,
  termName,
  loading,
  loadError,
  workspace,
  entries,
  enrolled,
  entryById,
  notices,
  weekCount,
  currentWeek,
  enrollmentWindow,
  submitting,
  verifications,
  verifying,
  feedback,
  loadTerms,
  loadWorkspace,
  selectTerm,
  submit,
  verify,
  pendingVerification,
} = useEnrollmentWorkspace();
const filters = computed(() => readFilters(route.query));
const chips = computed(() => describeConditions(filters.value));
const filtered = computed(() => entries.value.filter((e) => matchesEntry(e, filters.value)));
const pageSize = 6;
const page = computed(() =>
  Math.min(readPage(route.query), Math.max(1, Math.ceil(filtered.value.length / pageSize))),
);
const rows = computed(() =>
  filtered.value.slice((page.value - 1) * pageSize, page.value * pageSize),
);
const selected = computed(() => entryById.value.get(readPreview(route.query) ?? -1));
const previewPanel = ref<HTMLElement>();
const media = window.matchMedia('(max-width: 1100px)');
const compact = ref(media.matches);
const syncWidth = () => {
  compact.value = media.matches;
};
onMounted(() => media.addEventListener('change', syncWidth));
onUnmounted(() => media.removeEventListener('change', syncWidth));
const inlinePreview = computed(
  () => compact.value && rows.value.some((e) => e.section.id === selected.value?.section.id),
);
const detailOpen = ref(false);
const detail = ref<Entry | null>(null);
const confirmOpen = ref(false);
const action = ref<EnrollmentAction>('enroll');
const target = ref<Entry | null>(null);
const extraFilters = ref(
  Boolean(
    filters.value.department ||
    filters.value.category ||
    filters.value.weekday ||
    filters.value.period,
  ),
);
const campuses = computed(() => distinctValues(entries.value, (e) => e.section.campus));
const departments = computed(() => distinctValues(entries.value, (e) => e.section.department));
const categories = computed(() => distinctValues(entries.value, (e) => e.section.category));
const unread = computed(() => notices.value.filter((n) => n.unread).length);
function setFilters(state: FilterState) {
  void router.replace({
    query: { ...route.query, ...filtersToQuery(state), page: undefined, preview: undefined },
  });
}
function change<K extends keyof FilterState>(key: K, value: FilterState[K]) {
  setFilters({ ...filters.value, [key]: value });
}
async function preview(id?: number) {
  await router.replace({ query: { ...route.query, preview: id?.toString() } });
  if (id && window.matchMedia('(max-width: 1100px)').matches) {
    await nextTick();
    previewPanel.value?.scrollIntoView({ block: 'start' });
    previewPanel.value?.focus({ preventScroll: true });
  }
}
function showDetails(entry: Entry) {
  detail.value = entry;
  detailOpen.value = true;
}
function request(which: EnrollmentAction) {
  if (selected.value) {
    action.value = which;
    target.value = selected.value;
    confirmOpen.value = true;
  }
}
async function confirm() {
  if (!target.value) return;
  await submit(action.value, target.value);
  confirmOpen.value = false;
}
async function reload() {
  if (termsError.value) await loadTerms();
  await loadWorkspace();
}
</script>
<template>
  <div class="student-view">
    <TermBar
      title="选课工作区"
      :terms="terms"
      :term-id="termId"
      :term-name="termName"
      :terms-error="termsError"
      :window="enrollmentWindow"
      :checked-at="workspace?.checkedAt ?? null"
      :loading="loading"
      @select="selectTerm($event, LIST_QUERY_KEYS)"
      @refresh="reload"
    >
      <router-link v-if="unread" :to="{ path: '/timetable', query: { termId }, hash: '#notices' }"
        >{{ unread }} 条未读变更</router-link
      >
    </TermBar>
    <ActionStatus
      :feedback="feedback"
      :verifications="verifications"
      :verifying="verifying"
      @dismiss="feedback = null"
      @verify="verify"
      @locate="preview"
    />
    <el-alert v-if="loadError" :title="loadError" type="error" :closable="false"
      ><el-button text @click="reload">重新加载</el-button></el-alert
    >
    <div class="workspace-layout">
      <section class="course-list panel" aria-label="开课查询">
        <h2>开课查询</h2>
        <el-input
          :model-value="filters.keyword"
          aria-label="搜索课程"
          placeholder="输入课名、课程号或教师"
          clearable
          @update:model-value="change('keyword', $event)"
        />
        <div class="filter-row">
          <el-select
            aria-label="校区"
            placeholder="全部校区"
            :model-value="filters.campus || undefined"
            clearable
            @change="change('campus', $event || '')"
            ><el-option v-for="c in campuses" :key="c" :value="c"
          /></el-select>
          <el-button :aria-expanded="extraFilters" @click="extraFilters = !extraFilters">{{
            extraFilters ? '收起筛选' : '更多筛选'
          }}</el-button>
        </div>
        <div v-if="extraFilters" class="extra">
          <el-select
            aria-label="开课单位"
            placeholder="全部开课单位"
            clearable
            :model-value="filters.department || undefined"
            @change="change('department', $event || '')"
            ><el-option v-for="v in departments" :key="v" :value="v"
          /></el-select>
          <el-select
            aria-label="课程类别"
            placeholder="全部类别"
            clearable
            :model-value="filters.category || undefined"
            @change="change('category', $event || '')"
            ><el-option v-for="v in categories" :key="v" :value="v"
          /></el-select>
          <el-select
            aria-label="星期"
            placeholder="全部星期"
            clearable
            :model-value="filters.weekday ?? undefined"
            @change="change('weekday', $event || null)"
            ><el-option v-for="n in 7" :key="n" :value="n" :label="weekdayLabel(n)"
          /></el-select>
          <el-select
            aria-label="节次"
            placeholder="全部节次"
            clearable
            :model-value="filters.period ?? undefined"
            @change="change('period', $event || null)"
            ><el-option v-for="n in 12" :key="n" :value="n" :label="'第 ' + n + ' 节'"
          /></el-select>
        </div>
        <div class="switches">
          <el-checkbox :model-value="filters.hideFull" @change="change('hideFull', Boolean($event))"
            >隐藏已满</el-checkbox
          ><el-checkbox
            :model-value="filters.hideConflict"
            @change="change('hideConflict', Boolean($event))"
            >隐藏确定冲突</el-checkbox
          >
        </div>
        <div v-if="chips.length" class="chips">
          <el-tag
            v-for="chip in chips"
            :key="chip.key"
            closable
            @close="setFilters(clearFilter(filters, chip.key))"
            >{{ chip.label }}</el-tag
          >
        </div>
        <div class="count" aria-live="polite">
          {{ loading ? '正在读取教学班…' : filtered.length + ' 个教学班' }}
        </div>
        <article
          v-for="entry in rows"
          :key="entry.section.id"
          class="offering"
          :class="{ selected: selected?.section.id === entry.section.id }"
        >
          <div class="course-top">
            <div>
              <span class="code">{{ entry.section.code }} · {{ entry.section.classCode }} 班</span>
              <h3>{{ entry.section.name }}</h3>
            </div>
            <el-tag
              size="small"
              :type="
                entry.section.source
                  ? 'success'
                  : entry.check.conflicts.length
                    ? 'danger'
                    : entry.section.occupied >= entry.section.capacity
                      ? 'warning'
                      : 'info'
              "
              >{{
                entry.section.source
                  ? entry.section.source === 'ASSIGNED'
                    ? '已指选'
                    : '已选入'
                  : entry.check.conflicts.length
                    ? '时间冲突'
                    : entry.section.occupied >= entry.section.capacity
                      ? '已满'
                      : '余 ' + (entry.section.capacity - entry.section.occupied) + ' 席'
              }}</el-tag
            >
          </div>
          <p>
            {{ entry.section.teacher }} · {{ entry.section.campus }} ·
            {{ entry.section.credits }} 学分 · 已选 {{ entry.section.occupied }}/{{
              entry.section.capacity
            }}
          </p>
          <SectionSchedule :entry="entry" />
          <p class="assessment">考核 · {{ entry.section.assessment || '待发布' }}</p>
          <p v-if="entry.section.requiredMajor || entry.section.requiredYear">
            面向 {{ entry.section.requiredMajor || '各专业' }}
            {{ entry.section.requiredYear ? entry.section.requiredYear + ' 级' : '' }}
          </p>
          <div class="row-actions">
            <el-button size="small" @click="showDetails(entry)">课程详情</el-button
            ><el-button size="small" type="primary" plain @click="preview(entry.section.id)">{{
              entry.section.source ? '查看已选班' : '预览教学班'
            }}</el-button>
          </div>
          <div :id="'inline-preview-' + entry.section.id"></div>
        </article>
        <div v-if="!loading && !loadError && !rows.length" class="empty">
          <h3>没有匹配的教学班</h3>
          <p>{{ chips.map((c) => c.label).join(' · ') || '本学期暂无已发布教学班' }}</p>
          <el-button v-if="chips.length" @click="setFilters(emptyFilters())">清除筛选</el-button>
        </div>
        <el-pagination
          v-if="filtered.length > pageSize"
          layout="prev,pager,next"
          :current-page="page"
          :page-size="pageSize"
          :total="filtered.length"
          @current-change="router.replace({ query: { ...route.query, page: String($event) } })"
        />
      </section>
      <Teleport
        :disabled="!inlinePreview"
        :to="inlinePreview ? '#inline-preview-' + selected?.section.id : 'body'"
        ><aside ref="previewPanel" tabindex="-1" aria-label="课表预览">
          <CandidatePanel
            v-if="selected"
            :entry="selected"
            :enrolled="enrolled"
            :entry-by-id="entryById"
            :notices="notices"
            :week-count="weekCount"
            :current-week="currentWeek"
            :submitting="submitting[selected.section.id]"
            :pending="pendingVerification(selected.section.id)"
            :verifying="verifying === selected.section.id"
            compact
            @request="request"
            @close="preview()"
            @detail="showDetails(selected)"
            @jump="preview"
            @verify="verify"
          />
          <section v-else class="panel">
            <div class="section-title">
              <h2>我的正式课表</h2>
              <span>已选 {{ enrolled.length }} 个教学班</span>
            </div>
            <p class="hint">选择左侧教学班，可叠加预览安排并核对冲突。</p>
            <OverlayTimetable
              :enrolled="enrolled"
              :notices="notices"
              :week-count="weekCount"
              :current-week="currentWeek"
              dense
              interactive
              @select="preview"
            />
          </section></aside
      ></Teleport>
    </div>
    <SectionDetailDrawer v-model="detailOpen" :entry="detail" :term-name="termName" />
    <ConfirmActionDialog
      v-model="confirmOpen"
      :action="action"
      :entry="target"
      :enrolled="enrolled"
      :submitting="Boolean(target && submitting[target.section.id])"
      @confirm="confirm"
    />
  </div>
</template>
<style scoped src="./student-view.css"></style>
