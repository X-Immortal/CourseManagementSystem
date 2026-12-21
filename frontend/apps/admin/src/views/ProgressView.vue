<script setup lang="ts">
import {
  ElAlert,
  ElBacktop,
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElOption,
  ElRadioButton,
  ElRadioGroup,
  ElSelect,
  ElTag,
} from 'element-plus';
import { onBeforeUnmount, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { apiErrorMessage, usePortal } from '@cms/shared';
import { progressApi, useProgressQuery } from '@cms/shared/progress';
import ProgramPanel from '../progress/ProgramPanel.vue';

interface SourceStatus {
  key: string;
  label: string;
  status: string;
  count: number;
  detail: string;
}

interface SyncRunView {
  runId: number;
  status: string;
  sourceMode: string;
  sources: SourceStatus[];
  errorMessage: string | null;
}

const { api, refreshContext } = usePortal();
const route = useRoute();
const router = useRouter();
const client = progressApi(api);
const { data, error, loading, reload } = useProgressQuery(() => true, client.options);

const syncDialogOpen = ref(false);
const now = new Date();
const latestEntryYear = now.getMonth() >= 7 ? now.getFullYear() : now.getFullYear() - 1;
const recentYears = [
  latestEntryYear - 3,
  latestEntryYear - 2,
  latestEntryYear - 1,
  latestEntryYear,
];
const selectedYears = ref<number[]>([latestEntryYear]);
const importMode = ref<'keyword' | 'full_year'>('keyword');
const importKeyword = ref('');
const startingSync = ref(false);
const activeRun = ref<SyncRunView | null>(null);
const syncError = ref('');
let pollTimer: number | null = null;

function changed() {
  reload();
  void refreshContext();
}

function stopPolling() {
  if (pollTimer !== null) {
    window.clearTimeout(pollTimer);
    pollTimer = null;
  }
}

async function pollRun(runId: number): Promise<void> {
  try {
    const { data: run } = await api.get<SyncRunView>(`/admin/school-sync/programs/runs/${runId}`);
    activeRun.value = run;
    if (run.status === 'PENDING_AUTH' || run.status === 'RUNNING') {
      pollTimer = window.setTimeout(() => void pollRun(runId), 1200);
      return;
    }
    stopPolling();
    if (run.status === 'APPLIED' || run.status === 'PARTIAL') {
      ElMessage.success('南大培养方案同步完成');
      changed();
    } else if (run.errorMessage) {
      syncError.value = run.errorMessage;
    }
  } catch (e) {
    stopPolling();
    syncError.value = apiErrorMessage(e);
  }
}

async function startProgramSync(): Promise<void> {
  if (!selectedYears.value.length) {
    ElMessage.warning('请至少选择一个入学年份');
    return;
  }
  startingSync.value = true;
  syncError.value = '';
  try {
    const { data: res } = await api.post<{
      runId: number;
      status: string;
      authStartUrl: string | null;
    }>('/admin/school-sync/programs/start', {
      entryYears: selectedYears.value,
      keyword: importMode.value === 'keyword' ? importKeyword.value.trim() : '',
      fullYear: importMode.value === 'full_year',
    });
    syncDialogOpen.value = false;
    if (res.authStartUrl) {
      window.location.assign(res.authStartUrl);
      return;
    }
    await pollRun(res.runId);
  } catch (e) {
    syncError.value = apiErrorMessage(e);
  } finally {
    startingSync.value = false;
  }
}

onMounted(() => {
  const runIdParam = route.query.programSyncRunId;
  const errParam = route.query.syncError;
  if (typeof errParam === 'string' && errParam) {
    syncError.value = '南大统一身份认证会话已过期，请重新发起同步。';
  }
  if (typeof runIdParam === 'string' && /^\d+$/.test(runIdParam)) {
    const runId = Number(runIdParam);
    const nextQuery = { ...route.query };
    delete nextQuery.programSyncRunId;
    delete nextQuery.syncError;
    void router.replace({ query: nextQuery });
    void pollRun(runId);
  }
});

onBeforeUnmount(() => {
  stopPolling();
});
</script>

<template>
  <section class="admin-programs">
    <header class="page-head">
      <h1>培养方案库</h1>
      <el-button type="primary" @click="syncDialogOpen = true">从南大导入培养方案</el-button>
    </header>

    <el-alert
      v-if="syncError"
      :title="syncError"
      type="error"
      show-icon
      closable
      @close="syncError = ''"
    />

    <div v-if="activeRun" class="sync-banner">
      <div class="sync-banner-head">
        <strong>
          {{
            activeRun.status === 'RUNNING' || activeRun.status === 'PENDING_AUTH'
              ? '正在从南大培养方案库拉取完整模块树与课程清单…'
              : activeRun.status === 'APPLIED'
                ? '培养方案导入已完成'
                : activeRun.status === 'PARTIAL'
                  ? '培养方案部分导入完成'
                  : '培养方案导入失败'
          }}
        </strong>
        <el-tag
          size="small"
          :type="
            activeRun.status === 'APPLIED'
              ? 'success'
              : activeRun.status === 'FAILED'
                ? 'danger'
                : 'warning'
          "
        >
          {{ activeRun.status }}
        </el-tag>
      </div>
      <div v-if="activeRun.sources.length" class="sync-sources">
        <el-tag
          v-for="s in activeRun.sources"
          :key="s.key"
          size="small"
          effect="plain"
          :type="s.status === 'ok' ? 'success' : s.status === 'error' ? 'danger' : 'info'"
        >
          {{ s.label }}：{{ s.detail }}
        </el-tag>
      </div>
    </div>

    <p v-if="loading">正在读取培养方案列表…</p>
    <p v-if="error" role="alert">{{ error }} <el-button @click="reload">重试</el-button></p>
    <ProgramPanel v-if="data" :options="data" />

    <el-dialog v-model="syncDialogOpen" title="从南大导入完整培养方案" width="500px">
      <el-form label-position="top">
        <el-form-item label="导入模式">
          <el-radio-group v-model="importMode">
            <el-radio-button value="keyword">按关键词导入</el-radio-button>
            <el-radio-button value="full_year">全年全量导入</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="入学年份">
          <el-select
            v-model="selectedYears"
            multiple
            placeholder="选择要导入的年级"
            style="width: 100%"
          >
            <el-option
              v-for="y in [...recentYears].reverse()"
              :key="y"
              :value="y"
              :label="`${y} 级`"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          v-if="importMode === 'keyword'"
          label="专业 / 方案关键词（支持逗号分隔多个专业）"
        >
          <el-input
            v-model="importKeyword"
            placeholder="例如：汉语言文学, 计算机, 数学（留空默认导入前 5 个主修方案）"
            clearable
          />
        </el-form-item>
      </el-form>
      <p class="dialog-hint">
        <template v-if="importMode === 'full_year'">
          将拉取所选年级全部本科主修专业的完整模块树与课程清单（自动跳过库内已有完整方案，支持实时进度显示；单年级约耗时
          10–25 秒）。
        </template>
        <template v-else>
          授权后将拉取匹配专业的完整模块树、学分要求与课程清单（单次最多 15
          个方案），已有完整方案会自动跳过不被覆盖。
        </template>
      </p>
      <template #footer>
        <el-button @click="syncDialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="startingSync" @click="startProgramSync">
          前往南大认证并导入
        </el-button>
      </template>
    </el-dialog>
    <el-backtop :right="48" :bottom="56" :visibility-height="220" aria-label="回到顶部">
      <svg
        viewBox="0 0 24 24"
        width="18"
        height="18"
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
.admin-programs {
  max-width: 1200px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 16px;
  flex-wrap: wrap;
}

.page-head h1 {
  margin: 0 0 6px;
  font-size: 24px;
}

.page-head p {
  margin: 0;
  color: var(--cms-muted, #5c6574);
  font-size: 14px;
}

.sync-banner {
  background: var(--cms-surface, #fff);
  border: 1px solid var(--cms-border, #e2e8f0);
  border-radius: 10px;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.sync-banner-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.sync-sources {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.dialog-hint {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  color: var(--cms-muted, #475569);
}
</style>
