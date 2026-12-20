<script setup lang="ts">
import { ElTag } from 'element-plus';
import { computed } from 'vue';
import type { ProgramTreeNode } from './programTree';

const props = defineProps<{
  node: ProgramTreeNode;
  depth?: number;
  collapsedIds: Set<number>;
}>();

const emit = defineEmits<{
  toggle: [id: number];
}>();

const c = computed(() => props.node.category);
const level = computed(() => props.depth ?? 0);
const hasChildren = computed(() => props.node.children.length > 0);
const hasBody = computed(
  () => Boolean(props.node.cleanedNote) || props.node.courses.length > 0 || hasChildren.value,
);
const isCollapsed = computed(() => props.collapsedIds.has(c.value.id));

const thresholdText = computed(() => {
  const parts: string[] = [];
  if (c.value.minCredits > 0) parts.push(`最低 ${c.value.minCredits} 学分`);
  if (c.value.minCourses > 0) parts.push(`至少 ${c.value.minCourses} 门`);
  return parts.join(' · ');
});

const summaryMeta = computed(() => {
  const parts: string[] = [];
  if (hasChildren.value) parts.push(`${props.node.children.length} 个子项`);
  if (props.node.totalCourses > 0) parts.push(`${props.node.totalCourses} 门课程`);
  return parts.join(' · ');
});
</script>

<template>
  <article
    class="tree-node"
    :class="[
      level === 0 ? 'is-root' : 'is-child',
      c.requirementLevel === 'ADVISORY' ? 'is-advisory' : '',
      { 'has-children': hasChildren, 'is-collapsed': isCollapsed },
    ]"
  >
    <header
      class="node-head"
      :class="{ clickable: hasBody }"
      @click="hasBody && emit('toggle', c.id)"
    >
      <div class="node-title-wrap">
        <button
          v-if="hasBody"
          type="button"
          class="fold-btn"
          :aria-expanded="!isCollapsed"
          :aria-label="isCollapsed ? `展开 ${c.name}` : `收起 ${c.name}`"
          @click.stop="emit('toggle', c.id)"
        >
          <span class="fold-arrow" :class="{ open: !isCollapsed }" aria-hidden="true">▸</span>
        </button>
        <span v-else class="fold-spacer" aria-hidden="true">·</span>

        <h4 class="node-title">
          <span>{{ c.name }}</span>
          <el-tag v-if="c.choiceMode === 'CHOOSE_K'" size="small" type="primary" effect="plain">
            任选 {{ c.minSubgroups }} 条子路径
          </el-tag>
          <el-tag
            v-if="c.requirementLevel === 'ADVISORY'"
            size="small"
            type="warning"
            effect="plain"
          >
            附加参考（不计毕业达标）
          </el-tag>
        </h4>
      </div>

      <div class="node-right">
        <span v-if="thresholdText" class="threshold-chip cms-tabular">{{ thresholdText }}</span>
        <span v-if="summaryMeta" class="summary-meta">{{ summaryMeta }}</span>
      </div>
    </header>

    <div v-if="!isCollapsed && hasBody" class="node-body">
      <p v-if="node.cleanedNote" class="node-note">{{ node.cleanedNote }}</p>

      <div v-if="node.courses.length" class="course-table-wrap">
        <table class="course-table">
          <thead>
            <tr>
              <th style="width: 112px">课程代码</th>
              <th>课程名称</th>
              <th style="width: 72px">性质</th>
              <th style="width: 84px">学分</th>
              <th>说明</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="course in node.courses" :key="course.courseId">
              <td class="cms-mono">{{ course.code }}</td>
              <td>{{ course.name }}</td>
              <td>
                <el-tag size="small" :type="course.required ? 'danger' : 'info'" effect="plain">
                  {{ course.required ? '必选' : '可选' }}
                </el-tag>
              </td>
              <td class="cms-tabular">
                {{ course.creditOverride ?? course.catalogCredits }}
                <span
                  v-if="
                    course.creditOverride != null && course.creditOverride !== course.catalogCredits
                  "
                  class="muted"
                  >(目录 {{ course.catalogCredits }})</span
                >
              </td>
              <td class="muted">
                {{ course.ruleNote || (course.countsTowardTotal ? '—' : '仅满足条件不额外加分') }}
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="hasChildren" class="tree-children">
        <ProgramTreeNode
          v-for="child in node.children"
          :key="child.category.id"
          :node="child"
          :depth="level + 1"
          :collapsed-ids="collapsedIds"
          @toggle="emit('toggle', $event)"
        />
      </div>
    </div>
  </article>
</template>

<style scoped>
.tree-node.is-root {
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 8px;
  margin-bottom: 10px;
  overflow: hidden;
}
.tree-node.is-root > .node-head {
  padding: 10px 14px;
  background: var(--cms-bg-subtle);
  border-bottom: 1px solid var(--cms-border-subtle);
}
.tree-node.is-root.is-collapsed > .node-head {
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
.tree-node.is-advisory {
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

.node-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px 12px;
}
.node-head.clickable {
  cursor: pointer;
  user-select: none;
}
.node-title-wrap {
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
.node-title {
  margin: 0;
  font-size: 13.5px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  color: var(--cms-text-primary);
}
.tree-node.is-root > .node-head .node-title {
  font-size: 14.5px;
}
.node-right {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-left: auto;
  flex-wrap: wrap;
}
.threshold-chip {
  font-size: 12px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(9, 105, 96, 0.08);
  color: var(--cms-primary);
}
.summary-meta {
  font-size: 12px;
  color: var(--cms-text-muted);
}

.node-body {
  display: grid;
  gap: 8px;
}
.tree-node.is-child > .node-body {
  margin-top: 6px;
  padding-left: 26px;
}
.node-note {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--cms-text-secondary);
  white-space: pre-line;
}

.course-table-wrap {
  overflow-x: auto;
}
.course-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}
.course-table th,
.course-table td {
  text-align: left;
  padding: 6px 8px;
  border-bottom: 1px solid var(--cms-border-subtle);
  vertical-align: middle;
}
.course-table th {
  font-weight: 600;
  color: var(--cms-text-secondary);
  background: var(--cms-bg-subtle);
}
.muted {
  color: var(--cms-text-secondary);
}
</style>
