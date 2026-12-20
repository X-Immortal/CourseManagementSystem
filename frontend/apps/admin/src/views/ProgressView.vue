<script setup lang="ts">
import { ElAlert, ElButton, ElDialog, ElMessage, ElTag } from 'element-plus';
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
  startingSync.value = true;
  syncError.value = '';
  try {
    const { data: res } = await api.post<{
      runId: number;
      status: string;
      authStartUrl: string | null;
    }>('/admin/school-sync/programs/start', {
      entryYears: recentYears,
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
      <div>
        <h1>培养方案库</h1>
        <p>
          维护近 4
          年各专业本科培养方案与结构化课程规则树；学生在注册与个人中心可自主选择并切换对应年级和专业。
        </p>
      </div>
      <el-button type="primary" @click="syncDialogOpen = true"> 从南大教务同步培养方案 </el-button>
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
              ? '正在从南大本科生院培养方案库拉取近 4 年培养方案…'
              : activeRun.status === 'APPLIED'
                ? '培养方案同步已完成'
                : activeRun.status === 'PARTIAL'
                  ? '培养方案部分同步完成'
                  : '培养方案同步失败'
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
    <ProgramPanel v-if="data" :options="data" @changed="changed" />

    <el-dialog v-model="syncDialogOpen" title="从南大教务同步近 4 年培养方案" width="460px">
      <p class="dialog-hint">
        将跳转至南京大学统一身份认证完成一次只读授权，自动从本科生院培养方案库拉取近 4 年（<strong
          >{{ recentYears[0] }}–{{ recentYears[recentYears.length - 1] }} 级</strong
        >）本科培养方案并入库。已存在的精细化培养方案树将被自动保留、不会被覆盖。
      </p>
      <template #footer>
        <el-button @click="syncDialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="startingSync" @click="startProgramSync">
          前往南大认证并同步
        </el-button>
      </template>
    </el-dialog>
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
