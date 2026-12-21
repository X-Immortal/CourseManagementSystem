<script setup lang="ts">
import {
  ElAlert,
  ElBacktop,
  ElButton,
  ElInput,
  ElOption,
  ElSelect,
  ElTabPane,
  ElTabs,
  ElTag,
} from 'element-plus';
import { computed, nextTick, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { useStudentProgress } from '../progress/useStudentProgress';
import CategoryTreeNode, { type CategoryTreeItem } from '../progress/CategoryTreeNode.vue';
import {
  contributionStatusLabels,
  gradeText,
  ResultHistory,
  type CategoryProgress,
  type Confirmed,
} from '@cms/shared/progress';

const progressState = useStudentProgress();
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
} = progressState;
const recordKeyword = progressState.recordKeyword ?? ref('');
const recordTerm = progressState.recordTerm ?? ref('');
const recordTerms = progressState.recordTerms ?? computed<string[]>(() => []);

const route = useRoute();
const onlyIncomplete = ref(false);
const collapsedIds = ref<Set<number>>(new Set());
const focusedCategoryId = ref<number | null>(null);
const focusedCourseId = ref<number | null>(null);
let lastFocusKey = '';

function parsePositiveInt(value: unknown): number | null {
  const raw = Array.isArray(value) ? value[0] : value;
  if (typeof raw !== 'string' || !raw.trim()) return null;
  const num = Number(raw);
  return Number.isInteger(num) && num > 0 ? num : null;
}

const targetCategoryId = computed(() => parsePositiveInt(route.query.categoryId));
const targetCourseId = computed(() => parsePositiveInt(route.query.courseId));

function isSatisfied(c: CategoryProgress) {
  return c.status === 'SATISFIED' || c.status === 'ALTERNATIVE_NOT_NEEDED';
}

const fullTree = computed<CategoryTreeItem[]>(() => {
  const list = orderedCategories.value;
  const byParent = new Map<number | null, CategoryProgress[]>();
  for (const c of list) {
    const bucket = byParent.get(c.parentId) ?? [];
    bucket.push(c);
    byParent.set(c.parentId, bucket);
  }
  const build = (parentId: number | null): CategoryTreeItem[] =>
    (byParent.get(parentId) ?? []).map((item) => {
      const children = build(item.id);
      const incompleteDescendants = children.reduce(
        (sum, ch) => sum + (isSatisfied(ch.item) ? 0 : 1) + ch.incompleteDescendants,
        0,
      );
      return { item, children, incompleteDescendants };
    });
  return build(null);
});

const visibleTree = computed<CategoryTreeItem[]>(() => {
  if (!onlyIncomplete.value) return fullTree.value;
  const prune = (nodes: CategoryTreeItem[]): CategoryTreeItem[] =>
    nodes
      .map((n) => {
        const children = prune(n.children);
        const keep = !isSatisfied(n.item) || children.length > 0;
        if (!keep) return null;
        return { ...n, children };
      })
      .filter((n): n is CategoryTreeItem => n !== null);
  return prune(fullTree.value);
});

const allParentIds = computed(() => {
  const ids: number[] = [];
  const walk = (nodes: CategoryTreeItem[]) => {
    for (const n of nodes) {
      if (n.children.length) {
        ids.push(n.item.id);
        walk(n.children);
      }
    }
  };
  walk(fullTree.value);
  return ids;
});

const satisfiedLeafIds = computed(() => {
  const ids: number[] = [];
  const walk = (nodes: CategoryTreeItem[]) => {
    for (const n of nodes) {
      if (!n.children.length && isSatisfied(n.item)) {
        ids.push(n.item.id);
      }
      walk(n.children);
    }
  };
  walk(fullTree.value);
  return ids;
});

// 初次加载或切换方案时，默认折叠已达标叶子节点的展开内容，保留树干层级可见
watch(
  () => data.value?.version?.id,
  () => {
    collapsedIds.value = new Set(satisfiedLeafIds.value);
    if (targetCategoryId.value !== null) {
      void focusTargetCategory(targetCategoryId.value, targetCourseId.value);
    }
  },
  { immediate: true },
);

watch(termId, () => {
  focusedCategoryId.value = null;
  focusedCourseId.value = null;
});

function collectAncestorIds(categoryId: number): number[] {
  const byId = new Map(orderedCategories.value.map((c) => [c.id, c]));
  const chain: number[] = [];
  let cur: CategoryProgress | undefined = byId.get(categoryId);
  while (cur) {
    chain.push(cur.id);
    cur = cur.parentId !== null ? byId.get(cur.parentId) : undefined;
  }
  return chain;
}

async function focusTargetCategory(categoryId: number, courseId: number | null) {
  const target = orderedCategories.value.find((c) => c.id === categoryId);
  if (!target) return;
  const key = `${data.value?.version?.id ?? ''}:${categoryId}:${courseId ?? ''}`;
  if (key === lastFocusKey && focusedCategoryId.value === categoryId) return;
  lastFocusKey = key;

  tab.value = 'plan';
  if (onlyIncomplete.value && isSatisfied(target)) {
    onlyIncomplete.value = false;
  }

  const next = new Set(collapsedIds.value);
  for (const id of collectAncestorIds(categoryId)) {
    next.delete(id);
  }
  collapsedIds.value = next;
  focusedCategoryId.value = categoryId;
  focusedCourseId.value = courseId;

  await nextTick();
  if (typeof requestAnimationFrame === 'function') {
    await new Promise<void>((resolve) => requestAnimationFrame(() => resolve()));
  }
  const el = document.getElementById(`progress-cat-${categoryId}`);
  if (el && typeof el.scrollIntoView === 'function') {
    el.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }
}

watch(
  [targetCategoryId, targetCourseId, () => orderedCategories.value.length],
  ([catId, courseId, len]) => {
    if (catId === null) {
      focusedCategoryId.value = null;
      focusedCourseId.value = null;
      lastFocusKey = '';
      return;
    }
    if (len > 0) {
      void focusTargetCategory(catId, courseId);
    }
  },
  { immediate: true },
);

function toggleNode(id: number) {
  const next = new Set(collapsedIds.value);
  if (next.has(id)) next.delete(id);
  else next.add(id);
  collapsedIds.value = next;
}

function expandAll() {
  collapsedIds.value = new Set();
}

function collapseAll() {
  collapsedIds.value = new Set(orderedCategories.value.map((c) => c.id));
}

function collapseSatisfied() {
  const ids = new Set<number>();
  const walk = (nodes: CategoryTreeItem[]) => {
    for (const n of nodes) {
      if (isSatisfied(n.item) && n.incompleteDescendants === 0) {
        ids.add(n.item.id);
      }
      walk(n.children);
    }
  };
  walk(fullTree.value);
  collapsedIds.value = ids;
}

const satisfiedCount = computed(() => orderedCategories.value.filter((c) => isSatisfied(c)).length);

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

const projectedCredits = computed(() => {
  if (!data.value) return 0;
  return Number(
    (data.value.counts.completedCredits + data.value.counts.studyingCredits).toFixed(2),
  );
});

const topModules = computed(() =>
  fullTree.value.map((n) => {
    const item = n.item;
    const done = item.counts.completedCredits;
    const studying = item.counts.studyingCredits;
    const target = item.minCredits;
    const donePct = isSatisfied(item)
      ? 100
      : target > 0
        ? Math.min(100, Math.round((done / target) * 100))
        : item.minCourses > 0
          ? Math.min(100, Math.round((item.counts.completedCourses / item.minCourses) * 100))
          : 0;
    const projPct = isSatisfied(item)
      ? 100
      : target > 0
        ? Math.min(100, Math.round(((done + studying) / target) * 100))
        : donePct;
    return {
      id: item.id,
      name: item.name,
      satisfied: isSatisfied(item),
      advisory: item.requirementLevel === 'ADVISORY',
      done,
      studying,
      target,
      remainingCredits: item.counts.remainingCredits,
      remainingCourses: item.counts.remainingCourses,
      donePct,
      projPct,
    };
  }),
);

const recordStats = computed(() => {
  const list = records.value;
  let totalContribution = 0;
  let weightedSum = 0;
  let scoredCredits = 0;
  let scoredCount = 0;
  for (const r of list) {
    totalContribution += r.totalCreditContribution;
    if (r.score !== null && Number.isFinite(r.score) && r.catalogCredits > 0) {
      weightedSum += r.score * r.catalogCredits;
      scoredCredits += r.catalogCredits;
      scoredCount += 1;
    }
  }
  return {
    count: list.length,
    totalContribution: Number(totalContribution.toFixed(2)),
    scoredCount,
    weightedAvg: scoredCredits > 0 ? (weightedSum / scoredCredits).toFixed(2) : null,
  };
});

function clearRecordFilters() {
  selectedCategory.value = null;
  recordFilter.value = 'all';
  recordKeyword.value = '';
  recordTerm.value = '';
}

function search(categoryId?: number, courseId?: number) {
  const query: Record<string, string> = { termId: String(termId.value) };
  if (categoryId) query.categoryId = String(categoryId);
  if (courseId) query.courseId = String(courseId);
  return { path: '/workspace', query };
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
function recordTag(status: Confirmed['contributionStatus']) {
  return status === 'COUNTED'
    ? 'success'
    : status === 'UNMATCHED_RULE'
      ? 'danger'
      : status === 'FAILED'
        ? 'info'
        : 'warning';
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
            <span v-if="data.counts.studyingCredits > 0" class="projected-pill">
              含在修预计 {{ projectedCredits }}（{{ studyingPercent }}%）
            </span>
          </div>
        </div>

        <div v-if="data.version" class="overall-bar" aria-hidden="true">
          <div class="overall-bar-studying" :style="{ width: studyingPercent + '%' }" />
          <div class="overall-bar-done" :style="{ width: totalPercent + '%' }" />
        </div>

        <div v-if="topModules.length" class="module-grid" aria-label="各培养模块达成概览">
          <button
            v-for="m in topModules"
            :key="m.id"
            type="button"
            class="module-card"
            :class="{
              done: m.satisfied,
              advisory: m.advisory,
              focused: focusedCategoryId === m.id,
            }"
            @click="focusTargetCategory(m.id, null)"
          >
            <div class="module-card-head">
              <span class="module-name">{{ m.name }}</span>
              <span class="module-pct cms-tabular">{{ m.donePct }}%</span>
            </div>
            <div class="module-bar" aria-hidden="true">
              <div class="module-bar-proj" :style="{ width: m.projPct + '%' }" />
              <div class="module-bar-done" :style="{ width: m.donePct + '%' }" />
            </div>
            <div class="module-card-foot cms-tabular">
              <span>{{ m.done }} / {{ m.target }} 分</span>
              <span v-if="m.satisfied" class="module-status ok">已达标</span>
              <span v-else-if="m.remainingCredits > 0" class="module-status">
                缺 {{ m.remainingCredits }} 分
              </span>
              <span v-else-if="m.remainingCourses > 0" class="module-status">
                缺 {{ m.remainingCourses }} 门
              </span>
            </div>
          </button>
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
              <template v-if="!data.version">毕业尚缺 —</template>
              <template v-else-if="data.counts.remainingCredits > 0">
                毕业尚缺 {{ data.counts.remainingCredits }} 学分<template
                  v-if="data.counts.remainingCourses > 0"
                  >（含 {{ data.counts.remainingCourses }} 门必选课）</template
                >
              </template>
              <template v-else-if="data.counts.remainingCourses > 0">
                毕业尚缺 {{ data.counts.remainingCourses }} 门必选课
              </template>
              <template v-else>已满足毕业学分与必选要求</template>
            </span>
          </div>
          <div class="quick">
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
            <el-button
              size="small"
              link
              type="primary"
              title="已通过但当前培养方案中没有对应归属规则的课程（如跨校/特殊课程或未配置规则的个案）"
              @click="filterRecords('unmatched')"
            >
              暂无对应规则 {{ data.pendingRecognition }} 门
            </el-button>
            <el-button
              size="small"
              link
              type="primary"
              title="已通过但对毕业总学分贡献为 0 的记录（如重修/重复通过、超出同类学分或门数上限如第 5 门体育、或仅满足条件不额外加分的项目）"
              @click="filterRecords('zero')"
            >
              零贡献记录 {{ zeroContribution }} 门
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
              <div class="plan-fold-controls">
                <span class="muted cms-tabular">
                  已达标 {{ satisfiedCount }} / {{ orderedCategories.length }}
                </span>
                <template v-if="orderedCategories.length">
                  <button type="button" class="fold-link" @click="expandAll">全部展开</button>
                  <button type="button" class="fold-link" @click="collapseSatisfied">
                    收起已达标
                  </button>
                  <button
                    v-if="allParentIds.length || orderedCategories.length"
                    type="button"
                    class="fold-link"
                    @click="collapseAll"
                  >
                    全部收起
                  </button>
                </template>
              </div>
            </div>

            <p v-if="data.version?.notes" class="notes">{{ data.version.notes }}</p>
            <p v-if="!visibleTree.length" class="muted">当前筛选下没有类别要求。</p>

            <div v-else class="tree-root-list">
              <CategoryTreeNode
                v-for="node in visibleTree"
                :key="node.item.id"
                :node="node"
                :term-id="termId"
                :collapsed-ids="collapsedIds"
                :focused-category-id="focusedCategoryId"
                :focused-course-id="focusedCourseId"
                @toggle="toggleNode"
                @drill="drill"
              />
            </div>
          </el-tab-pane>

          <el-tab-pane name="current" :label="`本学期在修 (${data.studying.length})`">
            <p v-if="!data.studying.length" class="muted">本学期暂无在修课程。</p>
            <article v-for="s in data.studying" :key="s.sectionId" class="studying-row">
              <div class="studying-main">
                <strong>{{ s.name }}</strong>
                <span class="muted cms-mono">{{ s.code }} · {{ s.classCode }}班</span>
                <el-tag size="small" effect="plain" type="success">
                  {{ s.source === 'ASSIGNED' ? '指选' : s.source === 'REQUIRED' ? '必选' : '自选' }}
                </el-tag>
                <el-tag
                  size="small"
                  effect="plain"
                  :type="s.pendingConfirmation ? 'warning' : 'info'"
                >
                  {{ s.pendingConfirmation ? '成绩待确认' : '正式在修' }}
                </el-tag>
              </div>
              <div class="studying-side">
                <span class="muted cms-tabular">{{ s.credits }} 学分</span>
                <router-link :to="{ path: '/timetable', query: { termId } }"
                  >查看课表 →</router-link
                >
              </div>
            </article>
          </el-tab-pane>

          <el-tab-pane name="results" label="已确认修读记录">
            <div class="filters">
              <el-input
                v-model="recordKeyword"
                size="small"
                clearable
                placeholder="搜索课号或课程名"
                aria-label="搜索已确认课程"
                style="width: 200px"
              />
              <el-select
                :model-value="selectedCategory ?? ''"
                size="small"
                aria-label="类别"
                style="width: 220px"
                @update:model-value="
                  (val) => (selectedCategory = typeof val === 'number' ? val : null)
                "
              >
                <el-option value="" label="全部类别" />
                <el-option v-for="c in data.categories" :key="c.id" :value="c.id" :label="c.path" />
              </el-select>
              <el-select
                v-if="recordTerms.length"
                v-model="recordTerm"
                size="small"
                clearable
                aria-label="学期"
                placeholder="全部学期"
                style="width: 150px"
              >
                <el-option value="" label="全部学期" />
                <el-option v-for="t in recordTerms" :key="t" :value="t" :label="t" />
              </el-select>
              <el-select
                v-model="recordFilter"
                size="small"
                aria-label="贡献情况"
                style="width: 150px"
              >
                <el-option value="all" label="全部记录" />
                <el-option value="counted" label="有效计入" />
                <el-option value="zero" label="零贡献记录" />
                <el-option value="unmatched" label="暂无对应规则" />
              </el-select>
              <el-button
                v-if="recordFilter !== 'all' || selectedCategory || recordKeyword || recordTerm"
                size="small"
                link
                type="primary"
                @click="clearRecordFilters"
                >清除筛选</el-button
              >
            </div>

            <div v-if="records.length" class="record-summary-bar cms-tabular">
              <span
                >当前显示 <strong>{{ recordStats.count }}</strong> 门</span
              >
              <span class="dot">·</span>
              <span
                >实计总学分 <strong>{{ recordStats.totalContribution }}</strong></span
              >
              <template v-if="recordStats.weightedAvg">
                <span class="dot">·</span>
                <span>
                  百分制学分加权均分 <strong>{{ recordStats.weightedAvg }}</strong>
                  <small class="muted">（{{ recordStats.scoredCount }} 门参与）</small>
                </span>
              </template>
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
              <p v-else-if="!r.passed" class="muted">未通过，不计入培养方案学分。</p>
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

    <el-backtop
      :right="48"
      :bottom="56"
      :visibility-height="220"
      title="回到顶部"
      aria-label="回到顶部"
    >
      <svg
        width="18"
        height="18"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="2.2"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
      >
        <path d="M12 19V5" />
        <path d="M5 12l7-7 7 7" />
      </svg>
    </el-backtop>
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
.overview-credits {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 6px;
}
.overview-credits strong {
  font-size: 20px;
  color: var(--cms-primary);
}
.projected-pill {
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--cms-primary-soft);
  color: var(--cms-primary);
  font-size: 12px;
  font-weight: 500;
}
.module-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(175px, 1fr));
  gap: 8px;
  margin: 10px 0 12px;
}
.module-card {
  display: grid;
  gap: 6px;
  padding: 8px 10px;
  border-radius: 6px;
  border: 1px solid var(--cms-border-subtle);
  background: var(--cms-bg-subtle);
  text-align: left;
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease;
}
.module-card:hover,
.module-card.focused {
  border-color: var(--cms-primary);
  background: color-mix(in srgb, var(--cms-primary-soft) 55%, var(--cms-bg-surface));
}
.module-card.done {
  border-color: rgba(22, 163, 74, 0.25);
}
.module-card-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 6px;
  font-size: 12.5px;
}
.module-name {
  font-weight: 600;
  color: var(--cms-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.module-pct {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--cms-primary);
  flex-shrink: 0;
}
.module-bar {
  position: relative;
  height: 5px;
  border-radius: 999px;
  background: rgba(15, 23, 42, 0.08);
  overflow: hidden;
}
.module-bar-proj {
  position: absolute;
  inset: 0 auto 0 0;
  background: rgba(9, 105, 96, 0.3);
}
.module-bar-done {
  position: absolute;
  inset: 0 auto 0 0;
  background: var(--cms-primary);
}
.module-card.done .module-bar-done {
  background: var(--cms-success);
}
.module-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  font-size: 11px;
  color: var(--cms-text-secondary);
}
.module-status.ok {
  color: var(--cms-success);
  font-weight: 600;
}
.studying-main,
.studying-side {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 10px;
}
.record-summary-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 10px;
  padding: 6px 10px;
  margin-bottom: 10px;
  border-radius: 6px;
  background: var(--cms-bg-subtle);
  font-size: 12.5px;
  color: var(--cms-text-secondary);
}
.record-summary-bar strong {
  color: var(--cms-text-primary);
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
.plan-filter-pills,
.plan-fold-controls {
  display: flex;
  align-items: center;
  gap: 6px 10px;
  flex-wrap: wrap;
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
.fold-link {
  border: 0;
  background: transparent;
  padding: 2px 4px;
  font-size: 12px;
  color: var(--cms-primary);
  cursor: pointer;
}
.fold-link:hover {
  text-decoration: underline;
}
.muted,
.notes {
  color: var(--cms-text-secondary);
}
.notes {
  white-space: pre-line;
  font-size: 12.5px;
  margin: 0 0 10px;
}
.tree-root-list {
  display: grid;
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
