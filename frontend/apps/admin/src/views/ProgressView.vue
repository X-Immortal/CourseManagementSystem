<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { toApiClientError, type PortalAuthModule } from '@cms/shared';
import type { AdminResultWorkspace, AdminResultItem } from './progress-types';
import ProgressConfirm, { type ResultAction } from './ProgressConfirm.vue';
import ProgressHistory from './ProgressHistory.vue';
import ProgressProgram from './ProgressProgram.vue';
const props = defineProps<{ authModule: PortalAuthModule }>();
const api = props.authModule.apiClient;
const route = useRoute(),
  tab = ref('records'),
  term = ref<number | undefined>(Number(route.query.termId) || undefined),
  status = ref('SUBMITTED'),
  keyword = ref('');
const data = ref<AdminResultWorkspace | null>(null),
  error = ref(''),
  success = ref(''),
  loading = ref(false),
  edit = ref(false),
  history = ref(false);
const target = ref<AdminResultItem | null>(null),
  action = ref<ResultAction>('confirm');
const labels: Record<string, string> = {
  SUBMITTED: '待确认',
  CONFIRMED: '已确认',
  RETURNED: '已退回',
  DRAFT: '草稿',
};
let seq = 0;
async function load() {
  const id = ++seq;
  loading.value = true;
  error.value = '';
  try {
    const res = await api.get<AdminResultWorkspace>('/admin/progress/results', {
      params: {
        status: status.value || undefined,
        termId: term.value,
        keyword: keyword.value || undefined,
      },
    });
    if (id === seq) data.value = res.data;
  } catch (e) {
    if (id === seq) error.value = toApiClientError(e).message;
  } finally {
    if (id === seq) loading.value = false;
  }
}
function open(kind: ResultAction, row: AdminResultItem | null) {
  target.value = row;
  action.value = kind;
  edit.value = true;
  success.value = '';
}
async function saved() {
  success.value = {
    confirm: '修读结果已确认，学生可查看认定明细。',
    return: '记录已退回教师修改。',
    correct: '更正已保存并写入历史。',
    direct: '修读结果已登记。',
  }[action.value];
  await load();
}
onMounted(load);
</script>
<template>
  <section class="review">
    <h1>成绩与培养方案</h1>
    <el-tabs v-model="tab"
      ><el-tab-pane label="成绩复核" name="records" /><el-tab-pane
        label="培养方案维护"
        name="programs"
    /></el-tabs>
    <ProgressProgram v-if="tab === 'programs'" :auth-module="authModule" />
    <div v-else class="panel">
      <div class="line">
        <h2>修读记录</h2>
        <el-button type="primary" plain :disabled="!data" @click="open('direct', null)"
          >直接登记成绩</el-button
        >
      </div>
      <div class="filters">
        <el-select
          v-model="term"
          clearable
          aria-label="筛选学期"
          placeholder="全部学期"
          @change="load"
          ><el-option v-for="t in data?.terms" :key="t.id" :value="t.id" :label="t.name"
        /></el-select>
        <el-select
          v-model="status"
          clearable
          aria-label="复核状态"
          placeholder="全部状态"
          @change="load"
          ><el-option
            v-for="(label, key) in labels"
            :key="key"
            :value="key"
            :label="label" /></el-select
        ><el-input
          v-model="keyword"
          clearable
          aria-label="检索修读记录"
          placeholder="学号、姓名或课程"
          @keyup.enter="load"
          @clear="load"
        /><el-button @click="load">查询</el-button>
      </div>
      <el-alert v-if="error" type="error" :title="error" :closable="false" /><el-alert
        v-if="success"
        type="success"
        :title="success"
        @close="success = ''"
      />
      <el-table v-loading="loading" :data="data?.records ?? []" empty-text="没有符合条件的修读记录"
        ><el-table-column label="学生" min-width="120"
          ><template #default="{ row }"
            ><strong>{{ row.studentName }}</strong
            ><br /><small>{{ row.studentUsername }}</small></template
          ></el-table-column
        ><el-table-column label="课程 / 学期" min-width="190"
          ><template #default="{ row }"
            >{{ row.courseName }} · {{ row.courseCode }}<br /><small
              >{{ row.termName }} {{ row.classCode ? row.classCode + ' 班' : '' }}</small
            ></template
          ></el-table-column
        ><el-table-column label="成绩 / 状态" min-width="110"
          ><template #default="{ row }"
            >{{ row.gradeLabel || row.score || '—' }} · {{ labels[row.status] }}</template
          ></el-table-column
        ><el-table-column label="认定" min-width="130"
          ><template #default="{ row }"
            >{{ row.recognizedCredits ?? '待复核' }} 学分<br /><small>{{
              row.categoryPath
            }}</small></template
          ></el-table-column
        ><el-table-column label="操作" min-width="160"
          ><template #default="{ row }"
            ><template v-if="row.status === 'SUBMITTED'"
              ><el-button link type="primary" @click="open('confirm', row)">复核确认</el-button
              ><el-button link @click="open('return', row)">退回修改</el-button></template
            ><template v-if="row.status === 'CONFIRMED'"
              ><el-button link type="primary" @click="open('correct', row)">更正</el-button
              ><el-button
                link
                @click="
                  target = row;
                  history = true;
                "
                >更正记录</el-button
              ></template
            ></template
          ></el-table-column
        ></el-table
      >
    </div>
    <ProgressConfirm
      v-if="data"
      v-model="edit"
      :workspace="data"
      :auth-module="authModule"
      :record="target"
      :action="action"
      @saved="saved"
    /><ProgressHistory v-model="history" :auth-module="authModule" :result-id="target?.resultId" />
  </section>
</template>
<style scoped>
.review {
  min-width: 0;
}
h1,
h2 {
  color: #18364f;
  margin: 0;
}
h1 {
  font-size: 24px;
  margin-bottom: 12px;
}
h2 {
  font-size: 18px;
}
.panel {
  padding: 18px;
  background: #fff;
  border: 1px solid #d7e0ea;
  border-radius: 7px;
}
.line,
.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.line {
  justify-content: space-between;
}
.filters {
  margin: 14px 0;
}
.filters .el-select,
.filters .el-input {
  width: min(190px, 100%);
}
small {
  color: #536579;
}
.el-alert {
  margin-bottom: 10px;
}
</style>
