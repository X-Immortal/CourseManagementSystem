<script setup lang="ts">
import { ElAlert, ElButton, ElOption, ElSelect, ElTabPane, ElTabs, ElTag } from 'element-plus';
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

function search(categoryId?: number, courseId?: number) {
  const query: Record<string, string> = { termId: String(termId.value) };
  if (categoryId) query.categoryId = String(categoryId);
  if (courseId) query.courseId = String(courseId);
  return { path: '/workspace', query };
}
function offeringDetail(line: CourseLine) {
  if (line.offeringStatus === 'OFFERED_CURRENT_TERM')
    return `本学期 ${line.currentSections ?? 0} 个教学班`;
  if (line.offeringStatus === 'OFFERED_HISTORICALLY')
    return `${line.offeringTermName || '历史学期'} 有班`;
  return '暂无开课数据';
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
    <h1>培养进度</h1>
    <p v-if="loading">正在读取培养进度…</p>
    <el-alert v-if="error" type="error" :closable="false"
      ><span>{{ error }}</span> <el-button @click="reload">重新读取</el-button></el-alert
    >
    <template v-if="data">
      <header class="plan-title">
        <div>
          <h2>{{ data.version?.name || '培养方案未配置' }}</h2>
          <span v-if="data.version"
            >{{ data.version.code }} · {{ data.version.entryYear }} 级 · {{ data.version.major }} ·
            {{ data.version.studyType }}</span
          >
          <span v-else>教务绑定方案后即可查看类别要求。</span>
        </div>
        <span v-if="data.version"
          >最低要求 <strong>{{ data.version.minCredits }}</strong> 学分</span
        >
      </header>
      <div class="totals">
        <div>
          <span>已获总学分（去重后）</span
          ><strong>{{ data.counts.completedCredits }} <small>学分</small></strong
          >{{ data.counts.completedCourses }} 门计入
        </div>
        <div>
          <span>本学期在修</span
          ><strong>{{ data.counts.studyingCredits }} <small>目录学分</small></strong
          >{{ data.counts.studyingCourses }} 门 · {{ data.pendingConfirmation }} 门待确认
        </div>
        <div>
          <span>毕业尚缺</span
          ><strong
            >{{ data.version ? data.counts.remainingCredits : '—' }} <small>学分</small></strong
          >{{ data.version ? data.counts.remainingCourses : '—' }} 门
        </div>
      </div>
      <div class="quick">
        <el-button link type="primary" @click="filterRecords('unmatched')"
          >暂无对应规则 {{ data.pendingRecognition }} 门</el-button
        >
        <el-button link type="primary" @click="filterRecords('zero')"
          >零贡献记录 {{ zeroContribution }} 门</el-button
        >
        <el-button
          link
          type="primary"
          @click="
            tab = 'results';
            selectedCategory = null;
            recordFilter = 'all';
          "
          >全部已确认记录 {{ data.confirmed.length }} 门</el-button
        >
      </div>
      <el-tabs v-model="tab">
        <el-tab-pane name="plan" label="类别要求">
          <p v-if="data.version?.notes">{{ data.version.notes }}</p>
          <p v-if="!orderedCategories.length">当前方案尚未配置结构化要求。</p>
          <article
            v-for="c in orderedCategories"
            :key="c.id"
            class="category-card"
            :class="[c.requirementLevel.toLowerCase(), c.status.toLowerCase()]"
            :style="{ marginLeft: Math.min(c.depth, 4) * 12 + 'px' }"
          >
            <header class="cat-head">
              <div>
                <h3>
                  {{ c.name }}
                  <el-tag :type="c.status === 'SATISFIED' ? 'success' : 'warning'" effect="plain">{{
                    nodeStatusLabels[c.status]
                  }}</el-tag>
                  <el-tag v-if="c.requirementLevel === 'ADVISORY'" type="warning" effect="plain"
                    >附加参考目标</el-tag
                  >
                  <el-tag v-if="c.choiceMode === 'CHOOSE_K'" effect="plain"
                    >{{ c.minSubgroups }} 条子路径满足即可</el-tag
                  >
                </h3>
                <p class="path">{{ c.path }}</p>
              </div>
              <div class="cat-progress">
                <strong>{{ c.counts.completedCredits }}</strong> / {{ c.minCredits }} 学分
                <span> · </span>
                <strong>{{ c.counts.completedCourses }}</strong> / {{ c.minCourses }} 门
              </div>
            </header>
            <p v-if="c.status === 'ALTERNATIVE_NOT_NEEDED'" class="alternative-note">
              已由「{{ c.satisfiedBy || '其他路径' }}」满足，无需补修，也不再计入欠账。
            </p>
            <p v-if="c.notes" class="notes">{{ c.notes }}</p>
            <div class="cat-actions">
              <router-link
                v-if="c.requirementLevel === 'GRADUATION' && c.status === 'IN_PROGRESS'"
                :to="search(c.id)"
                >查找本类别教学班 →</router-link
              >
              <el-button link type="primary" @click="drill(c.id)">查看确认记录</el-button>
              <span v-if="c.status === 'IN_PROGRESS' && needsCredit(c)" class="deficit"
                >尚缺 {{ c.counts.remainingCredits }} 学分 /
                {{ c.counts.remainingCourses }} 门</span
              >
            </div>
            <section v-if="c.studyingRequired.length" class="study-box">
              <h4>本学期已在修（不用再去找班）</h4>
              <div v-for="line in c.studyingRequired" :key="line.courseId" class="gap-line">
                <strong>{{ line.name }}</strong>
                <span
                  >{{ line.code }} · {{ line.classCode || '—' }} 班 ·
                  {{ line.source || '自选' }}</span
                >
                <router-link :to="{ path: '/timetable', query: { termId } }"
                  >查看本班安排 →</router-link
                >
              </div>
            </section>
            <section v-if="c.actionableMissing.length" class="missing-box">
              <h4>尚缺必选课</h4>
              <div v-for="line in c.actionableMissing" :key="line.courseId" class="gap-line">
                <router-link :to="search(c.id, line.courseId)"
                  >{{ line.code }} {{ line.name }}</router-link
                >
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
              {{ c.counts.remainingCourses }}
              门，可从课程池或自动匹配规则中的课程选择；请使用上方“查找本类别教学班”。
            </p>
            <details v-if="c.courses.length" class="course-list">
              <summary>
                课程清单（{{ c.courses.length }} 门）· 课程池 {{ c.poolCredits }} 学分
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
                    <td>{{ line.catalogCredits }}</td>
                    <td>{{ line.recognizedCredits ?? '—' }}</td>
                    <td>{{ line.ruleNote }}</td>
                  </tr>
                </tbody>
              </table>
            </details>
          </article>
        </el-tab-pane>
        <el-tab-pane name="current" label="本学期在修">
          <p v-if="!data.studying.length">本学期暂无在修课程。</p>
          <article v-for="s in data.studying" :key="s.sectionId" class="studying-row">
            <strong>{{ s.name }}</strong>
            <p>
              {{ s.code }} · {{ s.classCode }} 班 · {{ s.credits }} 目录学分 ·
              {{ s.pendingConfirmation ? '成绩待确认' : '正式在修' }} ·
              {{ s.source === 'ASSIGNED' ? '指选' : s.source === 'REQUIRED' ? '必选' : '自选' }}
            </p>
          </article>
        </el-tab-pane>
        <el-tab-pane name="results" label="已确认修读记录">
          <div class="filters">
            <div class="filter-field">
              <span>类别</span>
              <el-select
                :model-value="selectedCategory ?? ''"
                aria-label="类别"
                style="width: 260px"
                @update:model-value="
                  (val) => (selectedCategory = typeof val === 'number' ? val : null)
                "
              >
                <el-option value="" label="全部类别" />
                <el-option v-for="c in data.categories" :key="c.id" :value="c.id" :label="c.path" />
              </el-select>
            </div>
            <div class="filter-field">
              <span>贡献情况</span>
              <el-select v-model="recordFilter" aria-label="贡献情况" style="width: 190px">
                <el-option value="all" label="全部记录" />
                <el-option value="counted" label="有效计入" />
                <el-option value="zero" label="零贡献记录" />
                <el-option value="unmatched" label="暂无对应规则" />
              </el-select>
            </div>
            <el-button
              v-if="recordFilter !== 'all' || selectedCategory"
              link
              type="primary"
              @click="
                selectedCategory = null;
                setRecordFilter('all');
              "
              >清除筛选</el-button
            >
          </div>
          <p v-if="!records.length">截至所选学期，当前条件下暂无确认记录。</p>
          <article v-for="r in records" :key="r.id" class="record">
            <header>
              <div>
                <strong>{{ r.courseCode }} · {{ r.courseName }}</strong>
                <el-tag :type="recordTag(r.contributionStatus)" style="margin-left: 8px">{{
                  contributionStatusLabels[r.contributionStatus]
                }}</el-tag>
              </div>
              <span class="muted"
                >{{ r.confirmedName }} 确认于 {{ new Date(r.confirmedAt).toLocaleString() }}</span
              >
            </header>
            <p>
              {{ r.termName }} · {{ r.classCode ? r.classCode + ' 班' : '教务直录' }} ·
              {{ gradeText(r.score, r.gradeLabel, r.passed) }}
            </p>
            <dl class="credit-facts">
              <div>
                <dt>目录学分</dt>
                <dd>{{ r.catalogCredits }}</dd>
              </div>
              <div>
                <dt>规则认定值</dt>
                <dd>{{ r.recognizedCredits ?? '—' }}</dd>
              </div>
              <div>
                <dt>本次对总学分实际贡献</dt>
                <dd>{{ r.totalCreditContribution }}</dd>
              </div>
            </dl>
            <p v-if="r.matchedCategories.length" class="matches">
              命中要求：
              <span v-for="(m, i) in r.matchedCategories" :key="i" class="match">
                <router-link :to="search(m.categoryId)">{{ m.categoryPath }}</router-link>
                <small
                  >（{{ matchSource(m.matchSource) }} · 认定 {{ m.recognizedCredits ?? '—' }} 学分
                  <template v-if="!m.countsTowardTotal"> · 仅满足条件</template>
                  <template v-if="m.capped"> · 超出上限</template>
                  ）{{ m.ruleNote ? ' · ' + m.ruleNote : '' }}</small
                >
              </span>
            </p>
            <p v-else class="muted">已通过，但当前培养方案缺少对应规则，需教务核实或人工认定。</p>
            <p v-if="r.pendingReason" class="muted">{{ r.pendingReason }}</p>
            <details v-if="r.snapshots.length" class="snapshot-list">
              <summary>确认时快照（{{ r.snapshots.length }} 条）</summary>
              <p v-for="s in r.snapshots" :key="s.id" class="snapshot">
                {{ s.categoryPath || '未匹配当前方案' }} · {{ matchSource(s.matchSource) }} · 认定
                {{ s.recognizedCredits ?? '—' }} 学分 · {{ s.versionCode || '未绑定方案' }}
                <template v-if="!s.countsTowardTotal"> · 不计总学分</template>
                · {{ s.ruleNote }}
              </p>
            </details>
            <el-button link type="primary" @click="historyId = historyId === r.id ? null : r.id">
              {{ historyId === r.id ? '收起更正记录' : '查看更正记录' }}
            </el-button>
            <ResultHistory v-if="historyId === r.id" :id="r.id" role="student" />
          </article>
        </el-tab-pane>
      </el-tabs>
    </template>
  </section>
</template>
<style scoped>
.progress-page {
  max-width: 1120px;
  margin: auto;
}
.plan-title,
.totals,
.filters,
.quick {
  display: flex;
  gap: 18px;
  flex-wrap: wrap;
  align-items: center;
}
.quick {
  gap: 4px;
  margin-bottom: 8px;
}
.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;
}
.plan-title {
  align-items: center;
  justify-content: space-between;
}
.plan-title h2 {
  margin: 0;
}
.plan-title span,
.totals span,
.muted,
.hint,
.path,
.notes {
  color: var(--cms-text-secondary);
}
.totals {
  gap: 0;
  margin: 22px 0 10px;
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 6px;
}
.totals > div {
  flex: 1;
  min-width: 160px;
  padding: 16px;
  display: grid;
  justify-items: start;
}
.totals strong {
  font-size: 25px;
}
.totals small {
  font-size: 12px;
  font-weight: 400;
}
.category-card {
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 6px;
  padding: 14px 18px;
  margin: 12px 0;
}
.category-card.alternative_not_needed {
  opacity: 0.68;
}
.category-card.advisory {
  border-style: dashed;
  background: #fffaf0;
}
.cat-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 12px;
  align-items: start;
}
.cat-head h3 {
  margin: 0 0 4px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.cat-progress {
  white-space: nowrap;
  font-weight: 500;
}
.path {
  margin: 0;
  font-size: 12px;
}
.notes {
  white-space: pre-line;
  font-size: 13px;
}
.cat-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin: 10px 0;
}
.deficit {
  font-weight: 600;
}
.alternative-note {
  padding: 8px 10px;
  background: #f5f5f5;
  border-radius: 4px;
}
.study-box,
.missing-box {
  margin: 8px 0;
  padding: 8px 12px;
  border-left: 3px solid var(--cms-primary);
  background: #f7f9fc;
  border-radius: 3px;
}
.study-box h4,
.missing-box h4 {
  margin: 0 0 6px;
}
.gap-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 4px 0;
}
.open-gap {
  font-size: 13px;
  color: var(--cms-text-secondary);
}
.course-list {
  margin-top: 10px;
}
.course-list summary {
  cursor: pointer;
  color: var(--cms-primary);
}
.course-list table {
  width: 100%;
  border-collapse: collapse;
  margin-top: 8px;
  font-size: 13px;
}
.course-list th,
.course-list td {
  text-align: left;
  padding: 5px 6px;
  border-bottom: 1px solid var(--cms-border-color);
  vertical-align: top;
}
.course-list th {
  font-weight: 600;
  background: #f5f7fa;
}
.studying-row,
.record {
  background: var(--cms-bg-surface);
  border-bottom: 1px solid var(--cms-border-color);
  padding: 14px 18px;
}
.record header {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 8px;
}
.credit-facts {
  display: flex;
  flex-wrap: wrap;
  gap: 24px;
  margin: 8px 0;
}
.credit-facts div {
  display: grid;
  gap: 2px;
}
.credit-facts dt {
  color: var(--cms-text-secondary);
  font-size: 12px;
}
.credit-facts dd {
  margin: 0;
  font-weight: 600;
  font-size: 16px;
}
.matches {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.match {
  display: inline;
}
.match small {
  color: var(--cms-text-secondary);
}
.snapshot {
  margin: 4px 0;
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
