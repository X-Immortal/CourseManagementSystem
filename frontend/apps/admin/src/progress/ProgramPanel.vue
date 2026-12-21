<script setup lang="ts">
import { ElButton, ElOption, ElSelect, ElSelectV2 } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import { progressApi, useProgressQuery, type Options } from '@cms/shared/progress';
import ProgramTreeNode from './ProgramTreeNode.vue';
import {
  buildProgramTree,
  collectAllNodeIds,
  type ProgramTreeNode as TreeNode,
} from './programTree';
const props = defineProps<{ options: Options }>();
const client = progressApi(usePortal().api);
const version = ref<number | null>(null);
const yearFilter = ref<number | ''>('');
const availableYears = computed(() =>
  Array.from(new Set(props.options.versions.map((v) => v.entryYear))).sort((a, b) => b - a),
);
const filteredVersions = computed(() =>
  props.options.versions
    .filter((v) => !yearFilter.value || v.entryYear === yearFilter.value)
    .slice()
    .sort(
      (a, b) =>
        b.entryYear - a.entryYear ||
        a.major.localeCompare(b.major, 'zh-CN') ||
        a.name.localeCompare(b.name, 'zh-CN'),
    ),
);
const versionSelectOptions = computed(() =>
  filteredVersions.value.map((v) => ({
    value: v.id,
    label: `${v.entryYear}级 · ${v.name}`,
  })),
);
watch(
  filteredVersions,
  (list) => {
    if (!list.some((v) => v.id === version.value)) version.value = list[0]?.id ?? null;
  },
  { immediate: true },
);
const { data: plan, reload, loading, error: readError } = useProgressQuery(version, client.plan);
const treeRoots = computed(() => (plan.value ? buildProgramTree(plan.value) : []));
const allTreeIds = computed(() => collectAllNodeIds(treeRoots.value));
const collapsedIds = ref<Set<number>>(new Set());

function defaultCollapsedIds(nodes: TreeNode[]): Set<number> {
  const collapsed = new Set<number>();
  function walk(list: TreeNode[], depth: number) {
    for (const node of list) {
      // 默认展开模块骨架，仅折叠包含具体课程清单的叶子节点或较深节点，方便先看整体结构
      if ((node.courses.length > 0 && node.children.length === 0) || depth >= 2) {
        collapsed.add(node.category.id);
      }
      walk(node.children, depth + 1);
    }
  }
  walk(nodes, 0);
  return collapsed;
}

watch(
  () => plan.value?.version.id,
  () => {
    collapsedIds.value = defaultCollapsedIds(treeRoots.value);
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

function collapseToOutline() {
  collapsedIds.value = defaultCollapsedIds(treeRoots.value);
}

function collapseAll() {
  collapsedIds.value = new Set(allTreeIds.value);
}
</script>
<template>
  <section>
    <div class="line">
      <div class="field">
        <span>按年级筛选</span>
        <el-select v-model="yearFilter" clearable placeholder="全部年级" style="width: 130px">
          <el-option v-for="y in availableYears" :key="y" :value="y" :label="`${y} 级`" />
        </el-select>
      </div>
      <div class="field">
        <span>方案版本（共 {{ options.versions.length }} 个）</span>
        <el-select-v2
          v-model="version"
          :options="versionSelectOptions"
          filterable
          aria-label="方案版本"
          placeholder="输入专业、年级或名称搜索"
          style="width: 380px"
        />
      </div>
    </div>
    <p v-if="loading">正在读取版本…</p>
    <p v-if="readError">{{ readError }} <el-button @click="reload">重试</el-button></p>
    <template v-if="plan">
      <div class="plan-header-card">
        <div class="plan-header-top">
          <h3>{{ plan.version.name }}</h3>
        </div>
        <div class="plan-meta">
          <span>{{ plan.version.entryYear }} 级</span>
          <span>{{ plan.version.major }}</span>
          <span>{{ plan.version.studyType }}</span>
          <span v-if="plan.version.minCredits > 0" class="cms-tabular">
            毕业最低 {{ plan.version.minCredits }} 学分
          </span>
          <span class="cms-mono muted">编号 {{ plan.version.code }}</span>
        </div>
        <p v-if="plan.version.notes" class="plan-notes">{{ plan.version.notes }}</p>
      </div>

      <div class="tree-toolbar">
        <div class="tree-stats">
          <span>{{ treeRoots.length }} 个顶层模块</span>
          <span>{{ allTreeIds.length }} 个课程类别</span>
          <span>{{ plan.pool.length }} 门课程</span>
        </div>
        <div class="tree-actions">
          <el-button size="small" @click="expandAll">全部展开</el-button>
          <el-button size="small" @click="collapseToOutline">仅看结构</el-button>
          <el-button size="small" @click="collapseAll">全部收起</el-button>
        </div>
      </div>
      <div class="tree-list">
        <ProgramTreeNode
          v-for="node in treeRoots"
          :key="node.category.id"
          :node="node"
          :collapsed-ids="collapsedIds"
          @toggle="toggleNode"
        />
      </div>
    </template>
  </section>
</template>
<style scoped>
.line,
.fields {
  display: flex;
  align-items: end;
  flex-wrap: wrap;
  gap: 12px;
}
.field {
  display: grid;
  gap: 4px;
}
.plan-header-card {
  margin: 14px 0 12px;
  padding: 14px 16px;
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 8px;
}
.plan-header-top {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.plan-header-top h3 {
  margin: 0;
  font-size: 16px;
}
.plan-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  margin-top: 6px;
  font-size: 13px;
  color: var(--cms-text-secondary);
}
.plan-notes {
  margin: 8px 0 0;
  font-size: 13px;
  color: var(--cms-text-secondary);
  line-height: 1.5;
}
.muted {
  color: var(--cms-text-muted);
}
.tree-toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px 12px;
  margin: 10px 0;
}
.tree-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  font-size: 12.5px;
  color: var(--cms-text-secondary);
}
.tree-actions {
  display: flex;
  gap: 6px;
}
.tree-list {
  margin-top: 6px;
}
</style>
