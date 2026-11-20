<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import {
  toApiClientError,
  type PortalAuthModule,
  type StudentProgressOverview,
  type CategoryProgressNode,
  type StudentResultItem,
  type ResultTraceDetail,
} from '@cms/shared';
const props = defineProps<{ authModule: PortalAuthModule }>();
const api = props.authModule.apiClient;
const router = useRouter(),
  route = useRoute();
const data = ref<StudentProgressOverview | null>(null),
  busy = ref(false),
  error = ref(''),
  traceError = ref(''),
  tracing = ref(false);
let request = 0;
let traceRequest = 0;
const trace = ref<ResultTraceDetail | null>(null),
  showTrace = ref(false),
  tab = ref('completed'),
  filter = ref<CategoryProgressNode | null>(null);
const recordsHeading = ref<HTMLElement>();
const flat = computed(() => {
  const rows: { node: CategoryProgressNode; level: number }[] = [];
  function visit(nodes: CategoryProgressNode[], level: number) {
    for (const node of nodes) {
      rows.push({ node, level });
      visit(node.children, level + 1);
    }
  }
  visit(data.value?.categories ?? [], 0);
  return rows;
});
const activeCategory = ref<number | null>(null);
const category = computed(() => flat.value.find((r) => r.node.id === activeCategory.value)?.node);
const statuses: Record<string, string> = {
  COMPLETED: '已完成',
  IN_PROGRESS: '在修',
  FAILED: '未通过',
  PENDING_RECOGNITION: '待认定',
  NOT_TAKEN: '未修',
  PENDING_CONFIRMATION: '待教务确认',
};
const records = computed(() => {
  const d = data.value;
  if (!d) return [];
  const list =
    tab.value === 'failed'
      ? d.failedRecords
      : tab.value === 'pending'
        ? d.pendingRecognitionRecords
        : d.completedRecords;
  const node = filter.value;
  if (!node) return list;
  const ids = descendants(node).map((n) => n.id);
  return list.filter((r) => r.categoryId !== null && ids.includes(r.categoryId));
});
function descendants(n: CategoryProgressNode): CategoryProgressNode[] {
  return [n, ...n.children.flatMap(descendants)];
}
async function load(programId?: number) {
  const seq = ++request;
  busy.value = true;
  error.value = '';
  try {
    const res = await api.get<StudentProgressOverview>('/student/progress', {
      params: { programId },
    });
    if (seq === request) {
      data.value = res.data;
      activeCategory.value = null;
      filter.value = null;
    }
  } catch (e) {
    if (seq === request) error.value = toApiClientError(e).message;
  } finally {
    if (seq === request) busy.value = false;
  }
}
function seeRecords(key: string, node: CategoryProgressNode | null = null) {
  filter.value = node;
  tab.value = key;
  recordsHeading.value?.scrollIntoView({ block: 'start' });
}
function findCourses(n: CategoryProgressNode) {
  const pool = descendants(n)
    .flatMap((x) => x.courses)
    .filter((x) => !['COMPLETED', 'IN_PROGRESS'].includes(x.studentStatus))
    .map((c) => c.courseCode);
  if (pool.length)
    void router.push({
      path: '/workspace',
      query: { termId: route.query.termId, courseCodes: [...new Set(pool)].join(',') },
    });
}
async function openRecord(row: StudentResultItem) {
  const seq = ++traceRequest;
  showTrace.value = true;
  trace.value = null;
  traceError.value = '';
  tracing.value = true;
  try {
    const res = await api.get<ResultTraceDetail>('/student/progress/results/' + row.resultId);
    if (seq === traceRequest) trace.value = res.data;
  } catch (e) {
    if (seq === traceRequest) traceError.value = toApiClientError(e).message;
  } finally {
    if (seq === traceRequest) tracing.value = false;
  }
}
const date = (v: string | null) =>
  v ? new Date(v).toLocaleString('zh-CN', { hour12: false }) : '—';
onMounted(() => load());
</script>
<template>
  <div class="progress">
    <header>
      <h1>培养方案与进度</h1>
      <el-select v-if="data" :model-value="data.program.id" aria-label="培养方案版本" @change="load"
        ><el-option
          v-for="p in data.availablePrograms"
          :key="p.id"
          :value="p.id"
          :label="p.name + (p.isBound ? ' · 本人方案' : '')"
      /></el-select>
    </header>
    <el-alert v-if="error" type="error" :title="error" :closable="false"
      ><el-button text @click="load()">重新加载</el-button></el-alert
    >
    <p v-if="busy" role="status">正在读取培养进度…</p>
    <template v-if="data"
      ><section class="panel">
        <div class="line">
          <h2>{{ data.program.name }}</h2>
          <span
            >{{ data.program.studyType }} · 最低 {{ data.summary.requiredTotalCredits }} 学分</span
          >
        </div>
        <div class="metrics">
          <button @click="seeRecords('completed')">
            <small>已完成</small><b>{{ data.summary.completedCredits }}</b
            ><span>{{ data.summary.completedCourses }} 门已认定</span></button
          ><button @click="seeRecords('inProgress')">
            <small>在修</small><b>{{ data.summary.inProgressCredits }}</b
            ><span
              >{{ data.summary.inProgressCourses }} 门 ·
              {{ data.summary.pendingConfirmationCourses }} 门待确认</span
            ></button
          ><a href="#categories"
            ><small>尚缺</small><b>{{ data.summary.remainingCredits }}</b
            ><span>查看类别要求</span></a
          ><button @click="seeRecords('pending')">
            <small>待认定</small><b>{{ data.summary.pendingRecognitionCredits }}</b
            ><span>{{ data.summary.pendingRecognitionCourses }} 门待归属</span>
          </button>
        </div>
      </section>
      <section id="categories" class="panel">
        <h2>分类要求与课程池</h2>
        <div class="overflow">
          <table>
            <thead>
              <tr>
                <th>类别</th>
                <th>最低要求</th>
                <th>已完成</th>
                <th>在修</th>
                <th>尚缺</th>
                <th>课程池合计</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="r in flat" :key="r.node.id">
                <td :style="{ paddingLeft: 8 + r.level * 20 + 'px' }">
                  <el-button
                    link
                    type="primary"
                    @click="activeCategory = activeCategory === r.node.id ? null : r.node.id"
                    >{{ r.node.name }}</el-button
                  >
                </td>
                <td>
                  {{ r.node.minCredits }} 学分 <small>· {{ r.node.minCourses }} 门</small>
                </td>
                <td>
                  <el-button link type="primary" @click="seeRecords('completed', r.node)"
                    >{{ r.node.completedCredits }} 学分</el-button
                  >
                </td>
                <td>{{ r.node.inProgressCredits }}</td>
                <td>
                  {{ r.node.remainingCredits }} 学分
                  <small>· {{ r.node.remainingCourses }} 门</small>
                </td>
                <td>{{ r.node.poolCredits }} 学分 / {{ r.node.poolCourses }} 门</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="category" class="category">
          <div class="line">
            <h3>{{ category.fullPath }}</h3>
            <el-button text @click="activeCategory = null">收起</el-button>
          </div>
          <p>{{ category.notes || '暂无类别备注' }}</p>
          <p v-if="category.missingRequiredCourses.length">
            尚缺必选 · {{ category.missingRequiredCourses.map((c) => c.courseName).join('、') }}
          </p>
          <ul>
            <li v-for="c in descendants(category).flatMap((n) => n.courses)" :key="c.courseCode">
              {{ c.courseCode }} · {{ c.courseName }} · {{ c.catalogCredits }} 学分 ·
              {{ c.isRequired ? '必选' : '可选' }} ·
              {{ statuses[c.studentStatus] || c.studentStatus }}
            </li>
          </ul>
          <el-button
            v-if="
              descendants(category).some((n) =>
                n.courses.some((c) => !['COMPLETED', 'IN_PROGRESS'].includes(c.studentStatus)),
              )
            "
            type="primary"
            plain
            @click="findCourses(category)"
            >按本类缺口查课</el-button
          >
        </div>
      </section>
      <section ref="recordsHeading" class="panel">
        <div class="line">
          <h2>修读明细</h2>
          <el-tag v-if="filter" closable @close="filter = null">{{ filter.name }}</el-tag>
        </div>
        <el-tabs v-model="tab" @tab-click="filter = null"
          ><el-tab-pane label="已完成" name="completed" /><el-tab-pane
            label="在修与待确认"
            name="inProgress" /><el-tab-pane label="待认定" name="pending" /><el-tab-pane
            label="未通过"
            name="failed"
        /></el-tabs>
        <template v-if="tab === 'inProgress'"
          ><article v-for="i in data.inProgressRecords" :key="i.enrollmentId">
            <strong>{{ i.courseName }} · {{ i.classCode }} 班</strong>
            <p>
              {{ i.courseCode }} · {{ i.termName }} · {{ i.teacherName }} ·
              {{ i.catalogCredits }} 学分 · {{ statuses[i.resultStatus] || i.resultStatus }}
            </p>
          </article>
          <p v-if="!data.inProgressRecords.length">暂无在修记录。</p></template
        >
        <template v-else
          ><article v-for="r in records" :key="r.resultId">
            <div class="line">
              <strong
                >{{ r.courseName }} <small>{{ r.courseCode }}</small></strong
              ><el-button link type="primary" @click="openRecord(r)">查看认定明细</el-button>
            </div>
            <p>
              {{ r.termName }} · {{ r.categoryPath || '待归属' }} · 目录 {{ r.catalogCredits }} 学分
              · 认定 {{ r.recognizedCredits ?? '待定' }} 学分
            </p>
            <p v-if="r.pendingReason">{{ r.pendingReason }}</p>
          </article>
          <p v-if="!records.length">当前条件下没有修读记录。</p></template
        >
      </section></template
    >
    <el-drawer v-model="showTrace" title="学分认定明细" size="min(530px, 96vw)"
      ><p v-if="tracing">正在读取明细…</p>
      <el-alert v-if="traceError" :title="traceError" type="error" /><template v-if="trace"
        ><h2>{{ trace.record.courseName }}</h2>
        <p>
          {{ trace.record.courseCode }} · {{ trace.record.termName }} ·
          {{ trace.record.classCode ? trace.record.classCode + ' 班' : '历史修读记录' }}
        </p>
        <p>
          考核结果 · {{ trace.record.gradeLabel || trace.record.score }} ·
          {{ trace.record.passed ? '通过' : '未通过' }}
        </p>
        <div class="category">
          <b
            >目录 {{ trace.record.catalogCredits }} 学分 → 认定
            {{ trace.record.recognizedCredits ?? '待定' }} 学分</b
          >
          <p>{{ trace.record.categoryPath || '待归属' }}</p>
          <p>{{ trace.record.recognitionRule || trace.record.pendingReason }}</p>
        </div>
        <p>{{ trace.record.confirmedByName }} · {{ date(trace.record.confirmedAt) }} 确认</p>
        <h3>更正历史</h3>
        <article v-for="c in trace.corrections" :key="c.id">
          <strong>{{ c.reason }}</strong>
          <p>
            成绩 {{ c.prevScore ?? '—' }} → {{ c.newScore ?? '—' }} · 认定学分
            {{ c.prevRecognizedCredits ?? '—' }} → {{ c.newRecognizedCredits ?? '—' }}
          </p>
          <p>{{ c.newRecognitionRule }} · {{ c.correctedByName }} · {{ date(c.correctedAt) }}</p>
        </article>
        <p v-if="!trace.corrections.length">暂无更正记录。</p></template
      ></el-drawer
    >
  </div>
</template>
<style scoped>
.progress {
  display: grid;
  gap: 14px;
  min-width: 0;
}
.panel {
  min-width: 0;
  background: #fff;
  border: 1px solid #d7e0ea;
  padding: 18px;
  border-radius: 7px;
}
header,
.line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
header .el-select {
  width: min(100%, 310px);
}
h1,
h2,
h3 {
  margin: 0;
  color: #18364f;
}
h1 {
  font-size: 24px;
}
h2 {
  font-size: 18px;
}
.metrics {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
  margin-top: 14px;
}
.metrics button,
.metrics a {
  font: inherit;
  text-decoration: none;
  background: #f3f7fb;
  border: 1px solid #d9e3ed;
  border-radius: 6px;
  display: grid;
  text-align: left;
  padding: 13px;
  color: #213a50;
  cursor: pointer;
}
.metrics button:hover,
.metrics a:hover {
  border-color: #6186a5;
}
.metrics b {
  font-size: 29px;
  font-variant-numeric: tabular-nums;
}
.metrics small,
.metrics span,
small {
  color: #526679;
  font-size: 12px;
}
.overflow {
  overflow: auto;
}
table {
  border-collapse: collapse;
  width: 100%;
  margin-top: 10px;
}
th,
td {
  text-align: left;
  padding: 8px;
  border-bottom: 1px solid #dde4eb;
  white-space: nowrap;
}
th {
  background: #f3f6fa;
}
.category {
  margin-top: 10px;
  border-left: 3px solid #406785;
  background: #f2f6fa;
  padding: 12px;
}
article {
  padding: 10px 0;
  border-bottom: 1px solid #dce4eb;
}
article p {
  margin: 4px 0;
}
section {
  scroll-margin-top: 10px;
}
@media (max-width: 650px) {
  .metrics {
    grid-template-columns: repeat(2, 1fr);
  }
  .panel {
    padding: 12px;
  }
}
</style>
