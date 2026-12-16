<script setup lang="ts">
import { ElAlert, ElButton, ElOption, ElSelect, ElTabPane, ElTabs, ElTag } from 'element-plus';
import { computed, ref } from 'vue';
import { useStudentProgress, type RecordFilter } from '../progress/useStudentProgress';
import {
  contributionStatusLabels,
  gradeText,
  nodeStatusLabels,
  offeringLabels,
  ResultHistory,
  type CategoryProgress,
  type Confirmed,
  type CourseLine,
} from '@cms/shared/progress';

const {
  data,
  error,
  loading,
  reload,
  termId,
  selectedCategory,
  historyId,
  recordFilter,
  tab,
  orderedCategories,
  records,
  zeroContribution,
  drill,
  filterRecords,
} = useStudentProgress();

const onlyIncomplete = ref(false);

const visibleCategories = computed(() =>
  onlyIncomplete.value
    ? orderedCategories.value.filter(
        (c) => c.status !== 'SATISFIED' && c.status !== 'ALTERNATIVE_NOT_NEEDED',
      )
    : orderedCategories.value,
);

const satisfiedCount = computed(
  () =>
    orderedCategories.value.filter(
      (c) => c.status === 'SATISFIED' || c.status === 'ALTERNATIVE_NOT_NEEDED',
    ).length,
);

const totalPercent = computed(() => {
  const min = data.value?.version?.minCredits ?? 0;
  if (!min || !data.value) return 0;
  return Math.min(100, Math.round((data.value.counts.completedCredits / min) * 100));
});

const studyingPercent = computed(() => {
  const min = data.value?.version?.minCredits ?? 0;
  if (!min || !data.value) return 0;
  const completed = data.value.counts.completedCredits;
  const studying = data.value.counts.studyingCredits;
  return Math.min(100, Math.round(((completed + studying) / min) * 100));
});

function categoryPercent(c: CategoryProgress) {
  if (c.status === 'SATISFIED' || c.status === 'ALTERNATIVE_NOT_NEEDED') return 100;
  if (c.minCredits > 0) {
    return Math.min(100, Math.round((c.counts.completedCredits / c.minCredits) * 100));
  }
  if (c.minCourses > 0) {
    return Math.min(100, Math.round((c.counts.completedCourses / c.minCourses) * 100));
  }
  return 0;
}

function search(categoryId?: number, courseId?: number) {
  const query: Record<string, string> = { termId: String(termId.value) };
  if (categoryId) query.categoryId = String(categoryId);
  if (courseId) query.courseId = String(courseId);
  return { path: '/workspace', query };
}
function offeringDetail(line: CourseLine) {
  if (line.offeringStatus === 'OFFERED_CURRENT_TERM')
    return `本学期 ${line.currentSections ?? 0} 个班`;
  if (line.offeringStatus === 'OFFERED_HISTORICALLY')
    return `${line.offeringTermName || '历史学期'} 有班`;
  return '暂无开课';
}
function matchSource(source: string) {
  return source === 'POOL'
    ? '课程池'
    : source === 'RULE'
      ? '匹配规则'
      : source === 'MANUAL'
        ? '人工认定'
        : source;
}
function courseStatus(line: CourseLine) {
  return (
    {
      PASSED: '已通过',
      STUDYING: '本学期在修',
      NOT_TAKEN: '未修',
      CAP_REACHED: '超出上限',
    }[line.status] || line.status
  );
}
function hasOpenCredits(c: CategoryProgress) {
  return (
    c.status === 'IN_PROGRESS' &&
    !c.actionableMissing.length &&
    (c.counts.remainingCredits > 0 || c.counts.remainingCourses > 0)
  );
}
function needsCredit(c: CategoryProgress) {
  return c.counts.remainingCredits > 0 || c.counts.remainingCourses > 0;
}
function recordTag(status: Confirmed['contributionStatus']) {
  return status === 'COUNTED'
    ? 'success'
    : status === 'UNMATCHED_RULE'
      ? 'danger'
      : status === 'FAILED'
        ? 'info'
        : 'warning';
}
function setRecordFilter(value: RecordFilter) {
  recordFilter.value = value;
}
</script>

<template>
  <section class="progress-page">
    <h1 class="sr-only">培养进度</h1>
    <p v-if="loading" class="prog-status">正在读取培养进度…</p>
    <el-alert v-if="error" type="error" :closable="false">
      <span>{{ error }}</span>
      <el-button size="small" @click="reload">重新读取</el-button>
    </el-alert>

    <template v-if="data">
      <div class="overview-card">
        <div class="overview-top">
          <div class="plan-info">
            <h2>{{ data.version?.name || '培养方案未配置' }}</h2>
            <span v-if="data.version" class="muted">
              {{ data.version.code }} · {{ data.version.entryYear }}级 · {{ data.version.major }} ·
              {{ data.version.studyType }}
            </span>
            <span v-else class="muted">教务绑定方案后即可查看类别要求</span>
          </div>
          <div v-if="data.version" class="overview-credits cms-tabular">
            <strong>{{ data.counts.completedCredits }}</strong>
            <span class="muted"> / {{ data.version.minCredits }} 学分（{{ totalPercent }}%）</span>
          </div>
        </div>

        <div v-if="data.version" class="overall-bar" aria-hidden="true">
          <div class="overall-bar-studying" :style="{ width: studyingPercent + '%' }" />
          <div class="overall-bar-done" :style="{ width: totalPercent + '%' }" />
        </div>

        <div class="overview-foot">
          <div class="kpi-strip cms-tabular">
            <span>已获 {{ data.counts.completedCourses }} 门</span>
            <span class="dot">·</span>
            <span>
              本学期在修 {{ data.counts.studyingCourses }} 门（{{
                data.counts.studyingCredits
              }}
              学分<template v-if="data.pendingConfirmation"
                >，{{ data.pendingConfirmation }} 门待确认</template
              >）
            </span>
            <span class="dot">·</span>
            <span class="deficit-inline">
              毕业尚缺 {{ data.version ? data.counts.remainingCredits : '—' }} 学分 /
              {{ data.version ? data.counts.remainingCourses : '—' }} 门
            </span>
          </div>
          <div class="quick">
            <el-button size="small" link type="primary" @click="filterRecords('unmatched')">
              暂无对应规则 {{ data.pendingRecognition }} 门
            </el-button>
            <el-button size="small" link type="primary" @click="filterRecords('zero')">
              零贡献记录 {{ zeroContribution }} 门
            </el-button>
            <el-button
              size="small"
              link
              type="primary"
              @click="
                tab = 'results';
                selectedCategory = null;
                recordFilter = 'all';
              "
            >
              全部已确认记录 {{ data.confirmed.length }} 门
            </el-button>
          </div>
        </div>
      </div>

      <div class="prog-tabs-card">
        <el-tabs v-model="tab">
          <el-tab-pane name="plan" label="类别要求">
            <div class="plan-toolbar">
              <div class="plan-filter-pills">
                <button
                  type="button"
                  class="pill-btn"
                  :class="{ active: !onlyIncomplete }"
                  @click="onlyIncomplete = false"
                >
                  全部类别 ({{ orderedCategories.length }})
                </button>
                <button
                  type="button"
                  class="pill-btn"
                  :class="{ active: onlyIncomplete }"
                  @click="onlyIncomplete = true"
                >
                  仅看未完成 ({{ orderedCategories.length - satisfiedCount }})
                </button>
              </div>
              <span class="muted cms-tabular">
                已达标 {{ satisfiedCount }} / {{ orderedCategories.length }} 项
              </span>
            </div>

            <p v-if="data.version?.notes" class="notes">{{ data.version.notes }}</p>
            <p v-if="!visibleCategories.length" class="muted">当前筛选下没有类别要求。</p>

            <article
              v-for="c in visibleCategories"
              :key="c.id"
              class="category-card"
              :class="[c.requirementLevel.toLowerCase(), c.status.toLowerCase()]"
              :style="{ marginLeft: Math.min(c.depth, 4) * 14 + 'px' }"
            >
              <header class="cat-head">
                <div class="cat-title-wrap">
                  <h3>
                    {{ c.name }}
                    <el-tag
                      size="small"
                      :type="c.status === 'SATISFIED' ? 'success' : 'warning'"
                      effect="plain"
                      >{{ nodeStatusLabels[c.status] }}</el-tag
                    >
                    <el-tag
                      v-if="c.requirementLevel === 'ADVISORY'"
                      size="small"
                      type="warning"
                      effect="plain"
                      >参考目标</el-tag
                    >
                    <el-tag v-if="c.choiceMode === 'CHOOSE_K'" size="small" effect="plain">
                      任选 {{ c.minSubgroups }} 项
                    </el-tag>
                  </h3>
                  <span v-if="c.depth > 0" class="path">{{ c.path }}</span>
                </div>

                <div class="cat-right">
                  <div class="cat-progress cms-tabular">
                    <strong>{{ c.counts.completedCredits }}</strong> / {{ c.minCredits }} 学分
                    <span class="muted">
                      · {{ c.counts.completedCourses }}/{{ c.minCourses }} 门</span
                    >
                  </div>
                  <div class="mini-bar" aria-hidden="true">
                    <div
                      class="mini-bar-fill"
                      :class="{ done: c.status === 'SATISFIED' }"
                      :style="{ width: categoryPercent(c) + '%' }"
                    />
                  </div>
                </div>
              </header>

              <p v-if="c.status === 'ALTERNATIVE_NOT_NEEDED'" class="alternative-note">
                已由「{{ c.satisfiedBy || '其他路径' }}」满足，无需补修。
              </p>
              <p v-if="c.notes" class="notes">{{ c.notes }}</p>

              <div class="cat-actions">
                <router-link
                  v-if="c.requirementLevel === 'GRADUATION' && c.status === 'IN_PROGRESS'"
                  :to="search(c.id)"
                  >查找本类别教学班 →</router-link
                >
                <el-button size="small" link type="primary" @click="drill(c.id)"
                  >确认记录</el-button
                >
                <span
                  v-if="c.status === 'IN_PROGRESS' && needsCredit(c)"
                  class="deficit cms-tabular"
                  >尚缺 {{ c.counts.remainingCredits }} 学分 /
                  {{ c.counts.remainingCourses }} 门</span
                >
              </div>

              <section v-if="c.studyingRequired.length" class="study-box">
                <h4>本学期已在修</h4>
                <div v-for="line in c.studyingRequired" :key="line.courseId" class="gap-line">
                  <strong>{{ line.name }}</strong>
                  <span class="muted cms-mono">{{ line.code }}</span>
                  <span class="muted"
                    >{{ line.classCode || '—' }}班 · {{ line.source || '自选' }}</span
                  >
                  <router-link :to="{ path: '/timetable', query: { termId } }"
                    >看课表 →</router-link
                  >
                </div>
              </section>

              <section v-if="c.actionableMissing.length" class="missing-box">
                <h4>尚缺必选课</h4>
                <div v-for="line in c.actionableMissing" :key="line.courseId" class="gap-line">
                  <router-link :to="search(c.id, line.courseId)">
                    {{ line.code }} {{ line.name }}
                  </router-link>
                  <el-tag
                    size="small"
                    :type="
                      line.offeringStatus === 'OFFERED_CURRENT_TERM'
                        ? 'success'
                        : line.offeringStatus === 'OFFERED_HISTORICALLY'
                          ? 'info'
                          : 'warning'
                    "
                    >{{ offeringLabels[line.offeringStatus] }}</el-tag
                  >
                  <span class="hint">{{ offeringDetail(line) }}</span>
                </div>
              </section>

              <p v-if="hasOpenCredits(c)" class="open-gap">
                尚缺 {{ c.counts.remainingCredits }} 学分 /
                {{ c.counts.remainingCourses }} 门，可点上方“查找本类别教学班”选修。
              </p>

              <details v-if="c.courses.length" class="course-list">
                <summary>
                  课程清单（{{ c.courses.length }} 门 · 课程池 {{ c.poolCredits }} 学分）
                </summary>
                <table>
                  <thead>
                    <tr>
                      <th>课程</th>
                      <th>要求</th>
                      <th>状态</th>
                      <th>目录学分</th>
                      <th>认定学分</th>
                      <th>规则依据</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="line in c.courses" :key="line.courseId">
                      <td>{{ line.code }} · {{ line.name }}</td>
                      <td>{{ line.required ? '必选' : '可选' }}</td>
                      <td>{{ courseStatus(line) }}</td>
                      <td class="cms-tabular">{{ line.catalogCredits }}</td>
                      <td class="cms-tabular">{{ line.recognizedCredits ?? '—' }}</td>
                      <td>{{ line.ruleNote }}</td>
                    </tr>
                  </tbody>
                </table>
              </details>
            </article>
          </el-tab-pane>

          <el-tab-pane name="current" :label="`本学期在修 (${data.studying.length})`">
            <p v-if="!data.studying.length" class="muted">本学期暂无在修课程。</p>
            <article v-for="s in data.studying" :key="s.sectionId" class="studying-row">
              <strong>{{ s.name }}</strong>
              <span class="muted">
                {{ s.code }} · {{ s.classCode }}班 · {{ s.credits }} 学分 ·
                {{ s.pendingConfirmation ? '成绩待确认' : '正式在修' }} ·
                {{ s.source === 'ASSIGNED' ? '指选' : s.source === 'REQUIRED' ? '必选' : '自选' }}
              </span>
            </article>
          </el-tab-pane>

          <el-tab-pane name="results" label="已确认修读记录">
            <div class="filters">
              <el-select
                :model-value="selectedCategory ?? ''"
                size="small"
                aria-label="类别"
                style="width: 260px"
                @update:model-value="
                  (val) => (selectedCategory = typeof val === 'number' ? val : null)
                "
              >
                <el-option value="" label="全部类别" />
                <el-option v-for="c in data.categories" :key="c.id" :value="c.id" :label="c.path" />
              </el-select>
              <el-select
                v-model="recordFilter"
                size="small"
                aria-label="贡献情况"
                style="width: 170px"
              >
                <el-option value="all" label="全部记录" />
                <el-option value="counted" label="有效计入" />
                <el-option value="zero" label="零贡献记录" />
                <el-option value="unmatched" label="暂无对应规则" />
              </el-select>
              <el-button
                v-if="recordFilter !== 'all' || selectedCategory"
                size="small"
                link
                type="primary"
                @click="
                  selectedCategory = null;
                  setRecordFilter('all');
                "
                >清除筛选</el-button
              >
            </div>

            <p v-if="!records.length" class="muted">截至所选学期，当前条件下暂无确认记录。</p>
            <article v-for="r in records" :key="r.id" class="record">
              <header>
                <div class="record-title">
                  <strong>{{ r.courseCode }} · {{ r.courseName }}</strong>
                  <el-tag size="small" :type="recordTag(r.contributionStatus)" effect="plain">
                    {{ contributionStatusLabels[r.contributionStatus] }}
                  </el-tag>
                  <span class="muted">
                    {{ r.termName }} · {{ r.classCode ? r.classCode + '班' : '教务直录' }} ·
                    {{ gradeText(r.score, r.gradeLabel, r.passed) }}
                  </span>
                </div>
                <span class="muted cms-tabular">
                  目录 {{ r.catalogCredits }} / 认定 {{ r.recognizedCredits ?? '—' }} / 实计
                  <strong>{{ r.totalCreditContribution }}</strong> 学分
                </span>
              </header>
              <p v-if="r.matchedCategories.length" class="matches">
                命中：
                <span v-for="(m, i) in r.matchedCategories" :key="i" class="match">
                  <router-link :to="search(m.categoryId)">{{ m.categoryPath }}</router-link>
                  <small
                    >（{{ matchSource(m.matchSource) }} · {{ m.recognizedCredits ?? '—' }}学分
                    <template v-if="!m.countsTowardTotal"> · 仅满足条件</template>
                    <template v-if="m.capped"> · 超上限</template>
                    ）</small
                  >
                </span>
              </p>
              <p v-else class="muted">已通过，但当前培养方案缺少对应规则。</p>
              <p v-if="r.pendingReason" class="muted">{{ r.pendingReason }}</p>
              <div class="record-foot">
                <details v-if="r.snapshots.length" class="snapshot-list">
                  <summary>确认时快照（{{ r.snapshots.length }}）</summary>
                  <p v-for="s in r.snapshots" :key="s.id" class="snapshot">
                    {{ s.categoryPath || '未匹配当前方案' }} · {{ matchSource(s.matchSource) }} ·
                    认定 {{ s.recognizedCredits ?? '—' }} 学分 · {{ s.versionCode || '未绑定方案' }}
                    <template v-if="!s.countsTowardTotal"> · 不计总学分</template>
                    · {{ s.ruleNote }}
                  </p>
                </details>
                <el-button
                  size="small"
                  link
                  type="primary"
                  @click="historyId = historyId === r.id ? null : r.id"
                >
                  {{ historyId === r.id ? '收起更正记录' : '更正记录' }}
                </el-button>
                <span class="muted record-stamp">
                  {{ r.confirmedName }} · {{ new Date(r.confirmedAt).toLocaleString() }}
                </span>
              </div>
              <ResultHistory v-if="historyId === r.id" :id="r.id" role="student" />
            </article>
          </el-tab-pane>
        </el-tabs>
      </div>
    </template>
  </section>
</template>

<style scoped>
.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}
.progress-page {
  max-width: 1200px;
  margin: 0 auto;
}
.prog-status {
  padding: 12px;
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 8px;
  color: var(--cms-text-secondary);
}
.overview-card {
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 8px;
  padding: 14px 16px;
  margin-bottom: 12px;
}
.overview-top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.plan-info {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-wrap: wrap;
}
.plan-info h2 {
  margin: 0;
  font-size: 16px;
  color: var(--cms-text-primary);
}
.overview-credits strong {
  font-size: 20px;
  color: var(--cms-primary);
}
.overall-bar {
  position: relative;
  height: 7px;
  margin: 10px 0;
  border-radius: 999px;
  background: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-subtle);
  overflow: hidden;
}
.overall-bar-studying {
  position: absolute;
  inset: 0 auto 0 0;
  background: rgba(9, 105, 96, 0.28);
}
.overall-bar-done {
  position: absolute;
  inset: 0 auto 0 0;
  background: var(--cms-primary);
}
.overview-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px 16px;
  flex-wrap: wrap;
  font-size: 12.5px;
}
.kpi-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  color: var(--cms-text-secondary);
}
.dot {
  color: var(--cms-border-strong);
}
.deficit-inline {
  color: var(--cms-text-primary);
  font-weight: 600;
}
.quick {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.prog-tabs-card {
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 8px;
  padding: 8px 16px 16px;
}
.plan-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 10px;
  font-size: 12.5px;
}
.plan-filter-pills {
  display: flex;
  gap: 6px;
}
.pill-btn {
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--cms-border-color);
  background: var(--cms-bg-subtle);
  color: var(--cms-text-secondary);
  font-size: 12px;
  cursor: pointer;
}
.pill-btn.active {
  border-color: var(--cms-primary);
  background: var(--cms-primary-soft);
  color: var(--cms-primary);
  font-weight: 600;
}
.muted,
.hint,
.path,
.notes {
  color: var(--cms-text-secondary);
}
.category-card {
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-subtle);
  border-radius: 6px;
  padding: 10px 14px;
  margin: 8px 0;
}
.category-card.satisfied {
  background: #fafdfb;
}
.category-card.alternative_not_needed {
  opacity: 0.65;
}
.category-card.advisory {
  border-style: dashed;
  background: #fffcf5;
}
.cat-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 8px 14px;
  align-items: center;
}
.cat-title-wrap {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 4px 8px;
}
.cat-head h3 {
  margin: 0;
  font-size: 14px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.cat-right {
  display: flex;
  align-items: center;
  gap: 10px;
  white-space: nowrap;
}
.cat-progress {
  font-size: 12.5px;
}
.mini-bar {
  width: 72px;
  height: 5px;
  border-radius: 999px;
  background: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-subtle);
  overflow: hidden;
}
.mini-bar-fill {
  height: 100%;
  background: #d97706;
}
.mini-bar-fill.done {
  background: var(--cms-primary);
}
.path {
  font-size: 11.5px;
}
.notes {
  white-space: pre-line;
  font-size: 12.5px;
  margin: 4px 0 0;
}
.cat-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-top: 6px;
  font-size: 12.5px;
}
.deficit {
  font-weight: 600;
  color: var(--cms-warning);
}
.alternative-note {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--cms-text-muted);
}
.study-box,
.missing-box {
  margin: 8px 0 0;
  padding: 6px 10px;
  border-left: 3px solid var(--cms-primary);
  background: var(--cms-bg-subtle);
  border-radius: 3px;
  font-size: 12.5px;
}
.missing-box {
  border-left-color: var(--cms-warning);
}
.study-box h4,
.missing-box h4 {
  margin: 0 0 4px;
  font-size: 12px;
  color: var(--cms-text-secondary);
}
.gap-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 10px;
  padding: 2px 0;
}
.open-gap {
  margin: 6px 0 0;
  font-size: 12.5px;
  color: var(--cms-text-secondary);
}
.course-list {
  margin-top: 6px;
  font-size: 12.5px;
}
.course-list summary {
  cursor: pointer;
  color: var(--cms-primary);
}
.course-list table {
  width: 100%;
  border-collapse: collapse;
  margin-top: 6px;
  font-size: 12.5px;
}
.course-list th,
.course-list td {
  text-align: left;
  padding: 5px 6px;
  border-bottom: 1px solid var(--cms-border-subtle);
  vertical-align: top;
}
.course-list th {
  font-weight: 600;
  background: var(--cms-bg-subtle);
}
.filters {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  align-items: center;
  margin-bottom: 10px;
}
.studying-row,
.record {
  border-bottom: 1px solid var(--cms-border-subtle);
  padding: 10px 0;
  font-size: 13px;
}
.studying-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}
.record:last-child,
.studying-row:last-child {
  border-bottom: 0;
}
.record header {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 6px 12px;
  align-items: baseline;
}
.record-title {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 6px 8px;
}
.matches {
  margin: 5px 0 0;
  font-size: 12.5px;
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
}
.match small {
  color: var(--cms-text-secondary);
}
.record-foot {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 14px;
  margin-top: 6px;
  font-size: 12px;
}
.record-stamp {
  margin-left: auto;
}
.snapshot {
  margin: 3px 0;
  font-size: 12px;
}
.snapshot-list summary {
  cursor: pointer;
  color: var(--cms-primary);
}
a {
  color: var(--cms-primary);
}
</style>
