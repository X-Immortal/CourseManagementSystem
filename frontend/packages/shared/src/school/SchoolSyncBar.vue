<script setup lang="ts">
import { ElButton, ElTag } from 'element-plus';
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { apiErrorMessage } from '../http/client';
import { usePortal } from '../workspace/usePortal';
import { schoolSyncApi, type SyncRunView, type SyncStatusView } from './api';

const { api, reloadTerms, refreshContext, selectTerm } = usePortal();
const client = schoolSyncApi(api);
const route = useRoute();
const router = useRouter();

const status = ref<SyncStatusView | null>(null);
const busy = ref(false);
const message = ref('');
const errorText = ref('');
let pollTimer: number | null = null;

const isSnapshot = computed(() => status.value?.dataMode === 'SCHOOL_SNAPSHOT');

const syncedStamp = computed(() => {
  const raw = status.value?.syncedAt;
  if (!raw) return '';
  const d = new Date(raw);
  if (Number.isNaN(d.getTime())) return '';
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
});

const sourceSummary = computed(() => {
  const list = status.value?.sources ?? [];
  if (!list.length) return '';
  return list
    .filter((s) => s.status === 'ok' || s.status === 'partial')
    .map((s) => `${s.label} ${s.count}`)
    .join(' · ');
});

function stopPoll() {
  if (pollTimer !== null) {
    window.clearTimeout(pollTimer);
    pollTimer = null;
  }
}

async function refreshStatus() {
  try {
    status.value = await client.status();
  } catch {
    // 忽略初始化失败，不阻塞主页面
  }
}

async function notifyUpdated(nextTermId?: number | null) {
  await reloadTerms();
  if (nextTermId) {
    await selectTerm(nextTermId);
  }
  await refreshContext();
  window.dispatchEvent(new CustomEvent('cms:school-sync-updated'));
}

async function clearQueryParam(key: string) {
  if (!(key in route.query)) return;
  const next = { ...route.query };
  delete next[key];
  await router.replace({ query: next });
}

async function pollRun(runId: number, attempts = 0) {
  stopPoll();
  busy.value = true;
  errorText.value = '';
  message.value = '正在同步南大教务数据…';
  try {
    const run: SyncRunView = await client.run(runId);
    if (run.status === 'PENDING_AUTH' || run.status === 'RUNNING') {
      if (attempts > 90) {
        busy.value = false;
        message.value = '';
        errorText.value = '同步超时，请稍后重试';
        await clearQueryParam('syncRunId');
        return;
      }
      pollTimer = window.setTimeout(() => void pollRun(runId, attempts + 1), 1500);
      return;
    }
    busy.value = false;
    await clearQueryParam('syncRunId');
    await refreshStatus();
    if (run.status === 'APPLIED' || run.status === 'PARTIAL') {
      const partialNote = run.status === 'PARTIAL' ? '（部分数据源缺失，已写入可用数据）' : '';
      const termNote =
        run.termPublished === false && run.catalogTermCode
          ? ` · 下学期未发布，开课已回落至 ${run.catalogTermCode}`
          : '';
      message.value = `南大教务数据同步完成${partialNote}${termNote}`;
      await notifyUpdated(status.value?.currentTermId);
    } else {
      message.value = '';
      errorText.value = run.errorMessage || '同步失败，旧数据仍保留';
    }
  } catch (err) {
    busy.value = false;
    message.value = '';
    errorText.value = apiErrorMessage(err);
    await clearQueryParam('syncRunId');
  }
}

async function startImport() {
  busy.value = true;
  errorText.value = '';
  message.value = '';
  try {
    const created = await client.start();
    if (created.authStartUrl) {
      window.location.assign(created.authStartUrl);
      return;
    }
    await refreshStatus();
    message.value = '南大教务数据同步完成';
    await notifyUpdated(status.value?.currentTermId);
  } catch (err) {
    errorText.value = apiErrorMessage(err);
  } finally {
    busy.value = false;
  }
}

async function clearSnapshot() {
  busy.value = true;
  errorText.value = '';
  message.value = '';
  try {
    await client.clear();
    await refreshStatus();
    message.value = '已清除校方快照，恢复本地演示基线';
    await notifyUpdated(null);
  } catch (err) {
    errorText.value = apiErrorMessage(err);
  } finally {
    busy.value = false;
  }
}

onMounted(async () => {
  await refreshStatus();
  const syncError = route.query.syncError;
  if (syncError === 'auth_expired') {
    errorText.value = '南大认证会话已过期，请重新点击导入';
    await clearQueryParam('syncError');
  }
  const runIdParam = Number(route.query.syncRunId);
  if (Number.isInteger(runIdParam) && runIdParam > 0) {
    void pollRun(runIdParam);
  }
});

onUnmounted(stopPoll);
</script>

<template>
  <div class="sync-bar" aria-label="南大教务数据同步">
    <div class="sync-left">
      <el-tag :type="isSnapshot ? 'success' : 'info'" size="small" effect="plain">
        {{ isSnapshot ? '校方快照' : '本地基线' }}
      </el-tag>
      <span v-if="isSnapshot && syncedStamp" class="sync-meta">
        截至 {{ syncedStamp }}<template v-if="sourceSummary"> · {{ sourceSummary }}</template>
      </span>
      <span v-else class="sync-meta">未导入南大教务数据时使用本地基线</span>
    </div>
    <div class="sync-actions">
      <el-button size="small" type="primary" plain :loading="busy" @click="startImport">
        {{ isSnapshot ? '重新同步南大真实数据' : '导入南大真实数据' }}
      </el-button>
      <el-button v-if="isSnapshot" size="small" link :disabled="busy" @click="clearSnapshot">
        清除快照
      </el-button>
    </div>
    <p v-if="message" class="sync-msg" role="status">{{ message }}</p>
    <p v-if="errorText" class="sync-err" role="alert">{{ errorText }}</p>
  </div>
</template>

<style scoped>
.sync-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px 14px;
  padding: 8px 12px;
  margin-bottom: 12px;
  border: 1px solid var(--cms-border-subtle, #e2e8f0);
  border-radius: 8px;
  background: var(--cms-bg-subtle, #f8fafc);
  font-size: 13px;
}
.sync-left {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.sync-meta {
  color: var(--cms-text-secondary, #475569);
}
.sync-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.sync-msg {
  width: 100%;
  margin: 0;
  color: #15803d;
}
.sync-err {
  width: 100%;
  margin: 0;
  color: #b91c1c;
}
</style>
