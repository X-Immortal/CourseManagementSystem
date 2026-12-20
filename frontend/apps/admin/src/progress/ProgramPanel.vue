<script setup lang="ts">
import {
  ElAlert,
  ElButton,
  ElCheckbox,
  ElDialog,
  ElInput,
  ElInputNumber,
  ElOption,
  ElSelect,
  ElSelectV2,
  ElTag,
} from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  progressApi,
  useProgressQuery,
  useProgressAction,
  type Options,
  type NewVersion,
} from '@cms/shared/progress';
import CategoryEditor from './CategoryEditor.vue';
import ProgramTreeNode from './ProgramTreeNode.vue';
import { emptyCategory, versionDraft } from './planEditor';
import {
  buildProgramTree,
  collectAllNodeIds,
  type ProgramTreeNode as TreeNode,
} from './programTree';
const props = defineProps<{ options: Options }>();
const emit = defineEmits<{ changed: [] }>();
const client = progressApi(usePortal().api);
const version = ref<number | null>(null);
const yearFilter = ref<number | ''>('');
const onlyDetailed = ref(false);
const categoryCountByVersion = computed(() => {
  const map = new Map<number, number>();
  for (const c of props.options.categories) {
    map.set(c.versionId, (map.get(c.versionId) ?? 0) + 1);
  }
  return map;
});
function isDetailedVersion(versionId: number): boolean {
  return (categoryCountByVersion.value.get(versionId) ?? 0) > 1;
}
const detailedCount = computed(
  () => props.options.versions.filter((v) => isDetailedVersion(v.id)).length,
);
const availableYears = computed(() =>
  Array.from(new Set(props.options.versions.map((v) => v.entryYear))).sort((a, b) => b - a),
);
const filteredVersions = computed(() =>
  props.options.versions
    .filter(
      (v) =>
        (!yearFilter.value || v.entryYear === yearFilter.value) &&
        (!onlyDetailed.value || isDetailedVersion(v.id)),
    )
    .slice()
    .sort(
      (a, b) =>
        Number(isDetailedVersion(b.id)) - Number(isDetailedVersion(a.id)) ||
        b.entryYear - a.entryYear ||
        a.major.localeCompare(b.major, 'zh-CN') ||
        a.name.localeCompare(b.name, 'zh-CN'),
    ),
);
const versionSelectOptions = computed(() =>
  filteredVersions.value.map((v) => ({
    value: v.id,
    label: `${isDetailedVersion(v.id) ? '[完整规则] ' : '[仅目录] '}${v.entryYear}级 · ${v.name}`,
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
const { perform, error, busy, message } = useProgressAction();
const draft = ref<NewVersion | null>(null);
const jsonOpen = ref(false);
const jsonText = ref('');
const hasPlanDetails = computed(
  () =>
    !!plan.value &&
    (plan.value.categories.length > 1 || plan.value.pool.length > 0 || plan.value.rules.length > 0),
);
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
async function publish() {
  const value = draft.value;
  if (!value) return;
  if (
    await perform('新版本已发布。', async () => {
      version.value = await client.publish(value);
    })
  ) {
    draft.value = null;
    emit('changed');
  }
}
function exportJson() {
  if (!plan.value) return;
  jsonText.value = JSON.stringify(versionDraft(plan.value), null, 2);
  jsonOpen.value = true;
}
async function publishJson() {
  let value: NewVersion;
  try {
    value = JSON.parse(jsonText.value) as NewVersion;
  } catch {
    error.value = 'JSON 格式不正确，请检查后重试。';
    return;
  }
  if (
    await perform('结构化方案已发布。', async () => {
      version.value = await client.publish(value);
    })
  ) {
    jsonOpen.value = false;
    emit('changed');
  }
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
        <span>
          方案版本（完整规则 {{ detailedCount }} 个 / 共 {{ options.versions.length }} 个）
        </span>
        <el-select-v2
          v-model="version"
          :options="versionSelectOptions"
          filterable
          aria-label="方案版本"
          placeholder="输入专业、年级或名称搜索"
          style="width: 380px"
        />
      </div>
      <el-checkbox v-model="onlyDetailed">仅看完整规则方案</el-checkbox>
      <el-button @click="draft = versionDraft(null)">新建方案</el-button
      ><el-button :disabled="!plan" @click="draft = versionDraft(plan)">修订为新版本</el-button>
      <el-button :disabled="!plan" @click="exportJson">结构化导入 / 导出</el-button>
    </div>
    <p v-if="loading">正在读取版本…</p>
    <p v-if="readError">{{ readError }} <el-button @click="reload">重试</el-button></p>
    <template v-if="plan">
      <div class="plan-header-card">
        <div class="plan-header-top">
          <h3>{{ plan.version.name }}</h3>
          <el-tag size="small" :type="hasPlanDetails ? 'success' : 'info'">
            {{ hasPlanDetails ? '完整规则方案' : '基础目录方案' }}
          </el-tag>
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

      <el-alert
        v-if="!hasPlanDetails"
        type="info"
        show-icon
        :closable="false"
        title="该方案当前仅包含基础目录信息（年级、专业与总学分要求），尚未导入细分课程要求树。"
        description="学生注册与规划时可直接选择该专业；如需启用该专业的完整学分进度核算与缺口筛课，可点击上方「结构化导入 / 导出」补充课程要求树。"
        style="margin: 12px 0"
      />
      <template v-else>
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
    </template>
    <p v-if="message" role="status">{{ message }}</p>
    <p v-if="error && !draft" role="alert">{{ error }}</p>
    <el-dialog
      :model-value="!!draft"
      title="发布培养方案版本"
      width="min(980px,96vw)"
      :close-on-click-modal="false"
      @close="draft = null"
    >
      <form v-if="draft" @submit.prevent="publish">
        <div class="fields">
          <div class="field">
            <span>独立版本编号</span><el-input v-model="draft.code" required />
          </div>
          <div class="field"><span>方案名称</span><el-input v-model="draft.name" required /></div>
          <div class="field"><span>专业</span><el-input v-model="draft.major" required /></div>
          <div class="field">
            <span>入学年级</span>
            <el-input-number
              v-model="draft.entryYear"
              :min="1900"
              :max="2200"
              :controls="false"
              style="width: 140px"
            />
          </div>
          <div class="field">
            <span>修读类型</span><el-input v-model="draft.studyType" required />
          </div>
          <div class="field">
            <span>总最低学分</span>
            <el-input-number
              v-model="draft.minCredits"
              :min="0"
              :precision="2"
              :controls="false"
              style="width: 140px"
            />
          </div>
          <div class="field"><span>方案说明</span><el-input v-model="draft.notes" /></div>
        </div>
        <CategoryEditor
          v-for="(_, i) in draft.categories"
          :key="i"
          v-model="draft.categories[i]!"
          :catalog="options.courses"
          @remove="draft.categories.splice(i, 1)"
        />
        <el-button @click="draft.categories.push(emptyCategory())">添加顶层类别</el-button>
        <p v-if="error" role="alert">{{ error }}</p>
        <el-button type="primary" native-type="submit" :disabled="busy || !draft.categories.length"
          >发布新版本</el-button
        >
      </form>
    </el-dialog>
    <el-dialog
      v-model="jsonOpen"
      title="结构化导入 / 导出"
      width="min(880px, 96vw)"
      :close-on-click-modal="false"
    >
      <p>
        这里是完整的方案 JSON（含组合模式、要求级别、课程池、匹配规则）。可修改后按此 JSON
        发布；也可以把当前版本的 JSON 另存为文件。
      </p>
      <el-input v-model="jsonText" type="textarea" :rows="20" spellcheck="false" />
      <p v-if="error" role="alert">{{ error }}</p>
      <el-button type="primary" :disabled="busy || !jsonText.trim()" @click="publishJson"
        >按此 JSON 发布</el-button
      >
    </el-dialog>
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
