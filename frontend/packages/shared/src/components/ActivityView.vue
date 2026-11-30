<script setup lang="ts">
import { ElButton, ElInput, ElTable, ElTableColumn } from 'element-plus';
import { ref, watch } from 'vue';
import { usePortal } from '../workspace/usePortal';
import { apiErrorMessage } from '../http/client';
import {
  listActivities,
  activityLabels,
  type Activity,
  type ActivityAction,
} from '../workspace/activities';

const { api, termId } = usePortal();
const search = ref('');
const appliedSearch = ref('');
const action = ref<ActivityAction>();
const page = ref(0);
const allTerms = ref(false);
const entries = ref<Activity[]>([]);
const hasMore = ref(false);
const loading = ref(false);
const errorMessage = ref('');
let latest = 0;

async function refresh() {
  const request = ++latest;
  entries.value = [];
  hasMore.value = false;
  errorMessage.value = '';
  if (!termId.value && !allTerms.value) return;
  loading.value = true;
  try {
    const data = await listActivities(api, {
      termId: allTerms.value ? null : termId.value,
      page: page.value,
      search: appliedSearch.value,
      action: action.value,
    });
    if (request === latest) {
      entries.value = data.entries;
      hasMore.value = data.hasMore;
    }
  } catch (error) {
    if (request === latest) errorMessage.value = apiErrorMessage(error);
  } finally {
    if (request === latest) loading.value = false;
  }
}

function applySearch() {
  appliedSearch.value = search.value.trim();
  if (page.value === 0) void refresh();
  else page.value = 0;
}

watch(
  [termId, action, allTerms],
  () => {
    if (page.value === 0) void refresh();
    else page.value = 0;
  },
  { immediate: true },
);
watch(page, refresh);
</script>

<template>
  <section aria-labelledby="activity-heading">
    <h1 id="activity-heading">操作记录</h1>
    <form class="activity-controls" @submit.prevent="applySearch">
      <el-input
        v-model="search"
        aria-label="搜索操作记录"
        placeholder="搜索课程、姓名或操作说明"
        clearable
        @clear="applySearch"
      />
      <select v-model="action" aria-label="操作类型">
        <option :value="undefined">全部操作类型</option>
        <option v-for="(label, key) in activityLabels" :key="key" :value="key">{{ label }}</option>
      </select>
      <label><input v-model="allTerms" type="checkbox" /> 全部学期（含目录与方案）</label>
      <el-button native-type="submit" type="primary">查询</el-button>
    </form>
    <p v-if="errorMessage" role="alert">
      {{ errorMessage }} <el-button @click="refresh">重试</el-button>
    </p>
    <el-table v-else v-loading="loading" :data="entries" empty-text="未找到操作记录" row-key="id">
      <el-table-column label="操作时间" min-width="166"
        ><template #default="{ row }">{{
          new Date(row.occurredAt).toLocaleString('zh-CN', { hour12: false })
        }}</template></el-table-column
      >
      <el-table-column label="操作" min-width="136"
        ><template #default="{ row }">{{
          activityLabels[row.action as ActivityAction] ?? row.action
        }}</template></el-table-column
      >
      <el-table-column prop="actorName" label="操作人" min-width="100" />
      <el-table-column label="涉及学生" min-width="100"
        ><template #default="{ row }">{{ row.studentName || '—' }}</template></el-table-column
      >
      <el-table-column label="课程及班号" min-width="170"
        ><template #default="{ row }">{{
          [row.courseCode, row.courseName, row.classCode].filter(Boolean).join(' · ') || '—'
        }}</template></el-table-column
      >
      <el-table-column prop="detail" label="说明" min-width="210" />
    </el-table>
    <div class="pager">
      <el-button :disabled="page === 0 || loading" @click="page--">上一页</el-button
      ><span>第 {{ page + 1 }} 页</span
      ><el-button :disabled="!hasMore || loading" @click="page++">下一页</el-button>
    </div>
  </section>
</template>
<style scoped>
h1 {
  font-size: 24px;
  color: #19394b;
}
.activity-controls,
.pager {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
  margin: 16px 0;
}
.activity-controls .el-input {
  width: min(100%, 300px);
}
.activity-controls select {
  font: inherit;
  padding: 6px;
  color: inherit;
  border: 1px solid #abbcc3;
  border-radius: 4px;
}
.pager {
  justify-content: flex-end;
}
</style>
