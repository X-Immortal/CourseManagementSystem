<script setup lang="ts">
import { ElButton, ElTag } from 'element-plus';
import { computed } from 'vue';
import {
  nodeStatusLabels,
  offeringLabels,
  type CategoryProgress,
  type CourseLine,
} from '@cms/shared/progress';

export interface CategoryTreeItem {
  item: CategoryProgress;
  children: CategoryTreeItem[];
  incompleteDescendants: number;
}

const props = defineProps<{
  node: CategoryTreeItem;
  termId: number | null;
  collapsedIds: Set<number>;
  focusedCategoryId?: number | null;
  focusedCourseId?: number | null;
}>();

const emit = defineEmits<{
  toggle: [id: number];
  drill: [id: number];
}>();

const c = computed(() => props.node.item);
const hasChildren = computed(() => props.node.children.length > 0);
const isSatisfied = computed(
  () => c.value.status === 'SATISFIED' || c.value.status === 'ALTERNATIVE_NOT_NEEDED',
);
const isCollapsed = computed(() => props.collapsedIds.has(c.value.id));
const isFocused = computed(() => props.focusedCategoryId === c.value.id);
const shouldOpenCourseList = computed(
  () =>
    isFocused.value &&
    props.focusedCourseId != null &&
    c.value.courses.some((line) => line.courseId === props.focusedCourseId),
);

const hasBodyContent = computed(
  () =>
    Boolean(c.value.notes) ||
    c.value.status === 'ALTERNATIVE_NOT_NEEDED' ||
    c.value.studyingRequired.length > 0 ||
    c.value.actionableMissing.length > 0 ||
    hasOpenCredits.value ||
    c.value.courses.length > 0 ||
    (c.value.requirementLevel === 'GRADUATION' && c.value.status === 'IN_PROGRESS'),
);

const canCollapse = computed(() => hasChildren.value || hasBodyContent.value);

const percent = computed(() => {
  if (isSatisfied.value) return 100;
  if (c.value.minCredits > 0) {
    return Math.min(100, Math.round((c.value.counts.completedCredits / c.value.minCredits) * 100));
  }
  if (c.value.minCourses > 0) {
    return Math.min(100, Math.round((c.value.counts.completedCourses / c.value.minCourses) * 100));
  }
  return 0;
});

const hasOpenCredits = computed(
  () =>
    c.value.status === 'IN_PROGRESS' &&
    !c.value.actionableMissing.length &&
    (c.value.counts.remainingCredits > 0 || c.value.counts.remainingCourses > 0),
);

const needsCredit = computed(
  () => c.value.counts.remainingCredits > 0 || c.value.counts.remainingCourses > 0,
);

const deficitText = computed(() => {
  const { remainingCredits, remainingCourses } = c.value.counts;
  if (remainingCredits > 0 && remainingCourses > 0) {
    return `${remainingCredits} 学分（含 ${remainingCourses} 门必选）`;
  }
  if (remainingCredits > 0) return `${remainingCredits} 学分`;
  if (remainingCourses > 0) return `${remainingCourses} 门`;
  return '';
});

function searchLink(categoryId?: number, courseId?: number) {
  const query: Record<string, string> = { termId: String(props.termId ?? '') };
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
</script>

<template>
  <article
    :id="`progress-cat-${c.id}`"
    class="category-card tree-node"
    :class="[
      c.requirementLevel.toLowerCase(),
      c.status.toLowerCase(),
      c.depth === 0 ? 'is-root' : 'is-child',
      { 'has-children': hasChildren, 'is-collapsed': isCollapsed, 'is-focused': isFocused },
    ]"
  >
    <header
      class="cat-head"
      :class="{ clickable: canCollapse }"
      @click="canCollapse && emit('toggle', c.id)"
    >
      <div class="cat-title-wrap">
        <button
          v-if="canCollapse"
          type="button"
          class="fold-btn"
          :aria-expanded="!isCollapsed"
          :aria-label="isCollapsed ? `展开 ${c.name}` : `收起 ${c.name}`"
          @click.stop="emit('toggle', c.id)"
        >
          <span class="fold-arrow" :class="{ open: !isCollapsed }" aria-hidden="true">▸</span>
        </button>
        <span v-else class="fold-spacer" aria-hidden="true">·</span>

        <h3>
          <span class="cat-name">{{ c.name }}</span>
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
          <el-tag v-if="isFocused" size="small" type="primary" effect="light">当前定位</el-tag>
          <span v-if="hasChildren" class="child-summary">
            {{ node.children.length }} 子项<template v-if="node.incompleteDescendants">
              · {{ node.incompleteDescendants }} 未完成</template
            >
          </span>
        </h3>
      </div>

      <div class="cat-right" @click.stop>
        <span v-if="c.status === 'IN_PROGRESS' && needsCredit" class="deficit-chip cms-tabular">
          缺 {{ deficitText }}
        </span>
        <div class="cat-progress cms-tabular">
          <strong>{{ c.counts.completedCredits }}</strong> / {{ c.minCredits }} 学分
          <span class="muted"> · {{ c.counts.completedCourses }}/{{ c.minCourses }} 门</span>
        </div>
        <div class="mini-bar" aria-hidden="true">
          <div
            class="mini-bar-fill"
            :class="{ done: isSatisfied }"
            :style="{ width: percent + '%' }"
          />
        </div>
      </div>
    </header>

    <div v-if="!isCollapsed" class="node-body">
      <p v-if="c.status === 'ALTERNATIVE_NOT_NEEDED'" class="alternative-note">
        已由「{{ c.satisfiedBy || '其他路径' }}」满足，无需补修。
      </p>
      <p v-if="c.notes" class="notes">{{ c.notes }}</p>

      <div
        v-if="
          (c.requirementLevel === 'GRADUATION' && c.status === 'IN_PROGRESS') ||
          !hasChildren ||
          c.counts.completedCourses > 0
        "
        class="cat-actions"
      >
        <router-link
          v-if="c.requirementLevel === 'GRADUATION' && c.status === 'IN_PROGRESS'"
          :to="searchLink(c.id)"
          >查找本类别教学班 →</router-link
        >
        <el-button size="small" link type="primary" @click="emit('drill', c.id)"
          >查看确认记录</el-button
        >
      </div>

      <section v-if="c.studyingRequired.length" class="study-box">
        <h4>本学期已在修</h4>
        <div
          v-for="line in c.studyingRequired"
          :key="line.courseId"
          class="gap-line"
          :class="{ 'is-focused-course': isFocused && focusedCourseId === line.courseId }"
        >
          <strong>{{ line.name }}</strong>
          <span class="muted cms-mono">{{ line.code }}</span>
          <span class="muted">{{ line.classCode || '—' }}班 · {{ line.source || '自选' }}</span>
          <router-link :to="{ path: '/timetable', query: { termId } }">看课表 →</router-link>
        </div>
      </section>

      <section v-if="c.actionableMissing.length" class="missing-box">
        <h4>尚缺必选课</h4>
        <div v-for="line in c.actionableMissing" :key="line.courseId" class="gap-line">
          <router-link :to="searchLink(c.id, line.courseId)">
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

      <p v-if="hasOpenCredits && !hasChildren" class="open-gap">
        尚缺 {{ deficitText }}，可点上方“查找本类别教学班”选修。
      </p>

      <details v-if="c.courses.length" class="course-list" :open="shouldOpenCourseList">
        <summary>课程清单（{{ c.courses.length }} 门 · 课程池 {{ c.poolCredits }} 学分）</summary>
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
            <tr
              v-for="line in c.courses"
              :key="line.courseId"
              :class="{ 'is-focused-course': isFocused && focusedCourseId === line.courseId }"
            >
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

      <div v-if="hasChildren" class="tree-children">
        <CategoryTreeNode
          v-for="child in node.children"
          :key="child.item.id"
          :node="child"
          :term-id="termId"
          :collapsed-ids="collapsedIds"
          :focused-category-id="focusedCategoryId"
          :focused-course-id="focusedCourseId"
          @toggle="emit('toggle', $event)"
          @drill="emit('drill', $event)"
        />
      </div>
    </div>
  </article>
</template>

<style scoped>
.tree-node {
  scroll-margin-top: 84px;
}
.tree-node.is-focused {
  border-color: var(--cms-primary);
  box-shadow: 0 0 0 2px rgba(9, 105, 96, 0.18);
  animation: cat-focus-pulse 1.4s ease-out;
}
@keyframes cat-focus-pulse {
  0% {
    box-shadow: 0 0 0 5px rgba(9, 105, 96, 0.32);
  }
  100% {
    box-shadow: 0 0 0 2px rgba(9, 105, 96, 0.18);
  }
}
.gap-line.is-focused-course {
  background: rgba(9, 105, 96, 0.1);
  border-radius: 4px;
  padding: 2px 6px;
  margin: 0 -6px;
}
.course-list tr.is-focused-course {
  background: rgba(9, 105, 96, 0.1);
}
.tree-node.is-root {
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 8px;
  margin-bottom: 10px;
  overflow: hidden;
}
.tree-node.is-root > .cat-head {
  padding: 10px 14px;
  background: var(--cms-bg-subtle);
  border-bottom: 1px solid var(--cms-border-subtle);
}
.tree-node.is-root.is-collapsed > .cat-head {
  border-bottom: 0;
}
.tree-node.is-root > .node-body {
  padding: 10px 14px 12px;
}

.tree-node.is-child {
  position: relative;
  margin-top: 8px;
  padding: 8px 12px;
  border-radius: 6px;
  border: 1px solid var(--cms-border-subtle);
  background: var(--cms-bg-surface);
}
.tree-node.is-child::before {
  content: '';
  position: absolute;
  left: -14px;
  top: 18px;
  width: 14px;
  height: 1px;
  background: var(--cms-border-strong);
}
.tree-node.is-child.has-children {
  background: #fbfcfd;
}
.tree-node.satisfied.is-child {
  background: #fafdfb;
}
.tree-node.alternative_not_needed {
  opacity: 0.65;
}
.tree-node.advisory {
  border-style: dashed;
  background: #fffcf5;
}

.tree-children {
  position: relative;
  margin-top: 8px;
  margin-left: 8px;
  padding-left: 14px;
  border-left: 2px solid var(--cms-border-color);
}

.cat-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 8px 12px;
  align-items: center;
}
.cat-head.clickable {
  cursor: pointer;
  user-select: none;
}
.cat-title-wrap {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.fold-btn {
  display: inline-grid;
  place-items: center;
  width: 20px;
  height: 20px;
  padding: 0;
  border: 0;
  border-radius: 4px;
  background: transparent;
  color: var(--cms-text-secondary);
  cursor: pointer;
  flex-shrink: 0;
}
.fold-btn:hover {
  background: rgba(15, 23, 42, 0.06);
  color: var(--cms-text-primary);
}
.fold-arrow {
  display: inline-block;
  font-size: 12px;
  transition: transform 0.14s ease;
}
.fold-arrow.open {
  transform: rotate(90deg);
}
.fold-spacer {
  width: 20px;
  text-align: center;
  color: var(--cms-border-strong);
  flex-shrink: 0;
}
.cat-head h3 {
  margin: 0;
  font-size: 13.5px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.tree-node.is-root > .cat-head h3 {
  font-size: 14.5px;
}
.cat-name {
  color: var(--cms-text-primary);
}
.child-summary {
  font-size: 11.5px;
  font-weight: 400;
  color: var(--cms-text-muted);
}
.cat-right {
  display: flex;
  align-items: center;
  gap: 10px;
  white-space: nowrap;
  margin-left: auto;
}
.deficit-chip {
  font-size: 11.5px;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--cms-warning-bg);
  color: var(--cms-warning);
  font-weight: 600;
}
.cat-progress {
  font-size: 12.5px;
}
.mini-bar {
  width: 68px;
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

.node-body {
  display: grid;
  gap: 6px;
}
.tree-node.is-child > .node-body {
  margin-top: 6px;
  padding-left: 26px;
}
.muted,
.hint,
.notes {
  color: var(--cms-text-secondary);
}
.notes {
  white-space: pre-line;
  font-size: 12.5px;
  margin: 0;
}
.alternative-note {
  margin: 0;
  font-size: 12px;
  color: var(--cms-text-muted);
}
.cat-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  font-size: 12.5px;
}
.study-box,
.missing-box {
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
  margin: 0;
  font-size: 12.5px;
  color: var(--cms-text-secondary);
}
.course-list {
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
a {
  color: var(--cms-primary);
}
</style>
