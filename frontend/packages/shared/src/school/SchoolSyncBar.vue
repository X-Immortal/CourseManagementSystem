<script setup lang="ts">
import { ElButton, ElPopover, ElTag } from 'element-plus';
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
const open = ref(false);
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

const okSources = computed(() =>
  (status.value?.sources ?? []).filter((s) => s.status === 'ok' || s.status === 'partial'),
);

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
    open.value = true;
    await clearQueryParam('syncError');
  }
  const runIdParam = Number(route.query.syncRunId);
  if (Number.isInteger(runIdParam) && runIdParam > 0) {
    open.value = true;
    void pollRun(runIdParam);
  }
});

onUnmounted(stopPoll);
</script>

<template>
  <el-popover v-model:visible="open" placement="bottom-end" :width="320" trigger="click">
    <template #reference>
      <button
        type="button"
        class="sync-pill"
        :class="{ active: isSnapshot, busy, error: !!errorText }"
        aria-label="南大教务数据同步"
      >
        <span class="sync-dot" aria-hidden="true" />
        <span>{{ busy ? '同步中…' : isSnapshot ? '校方快照' : '本地基线' }}</span>
      </button>
    </template>
    <div class="sync-pop">
      <div class="sync-pop-head">
        <strong>教务数据源</strong>
        <el-tag :type="isSnapshot ? 'success' : 'info'" size="small" effect="plain">
          {{ isSnapshot ? '校方快照' : '本地基线' }}
        </el-tag>
      </div>
      <p v-if="isSnapshot && syncedStamp" class="sync-pop-time">最近同步：{{ syncedStamp }}</p>
      <p v-else class="sync-pop-time">当前使用本地演示基线，可导入南大真实教务数据。</p>
      <div v-if="isSnapshot && okSources.length" class="sync-pop-grid">
        <div v-for="s in okSources" :key="s.label" class="sync-stat">
          <span>{{ s.label }}</span>
          <strong class="cms-tabular">{{ s.count }}</strong>
        </div>
      </div>
      <p v-if="message" class="sync-msg" role="status">{{ message }}</p>
      <p v-if="errorText" class="sync-err" role="alert">{{ errorText }}</p>
      <div class="sync-pop-actions">
        <el-button size="small" type="primary" :loading="busy" @click="startImport">
          {{ isSnapshot ? '重新同步南大真实数据' : '导入南大真实数据' }}
        </el-button>
        <el-button v-if="isSnapshot" size="small" link :disabled="busy" @click="clearSnapshot">
          清除快照
        </el-button>
      </div>
    </div>
  </el-popover>
</template>

<style scoped>
.sync-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 10px;
  border-radius: 999px;
  border: 1px solid var(--cms-masthead-border);
  background: var(--cms-masthead-surface);
  color: #e6f2f5;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition:
    background-color 0.15s ease,
    border-color 0.15s ease;
}
.sync-pill:hover {
  background: var(--cms-masthead-surface-hover);
}
.sync-pill.error {
  border-color: rgba(248, 113, 113, 0.7);
}
.sync-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #94a3b8;
  flex-shrink: 0;
}
.sync-pill.active .sync-dot {
  background: #34d399;
}
.sync-pill.busy .sync-dot {
  background: #fbbf24;
}
.sync-pill.error .sync-dot {
  background: #f87171;
}
.sync-pop {
  display: grid;
  gap: 10px;
  font-size: 13px;
}
.sync-pop-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.sync-pop-time {
  margin: 0;
  font-size: 12px;
  color: var(--cms-text-secondary);
}
.sync-pop-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
}
.sync-stat {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 6px 8px;
  border-radius: 4px;
  background: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-subtle);
  font-size: 12px;
  color: var(--cms-text-secondary);
}
.sync-stat strong {
  color: var(--cms-text-primary);
  font-size: 13px;
}
.sync-pop-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 4px;
  border-top: 1px solid var(--cms-border-subtle);
}
.sync-msg {
  margin: 0;
  font-size: 12px;
  color: var(--cms-success);
}
.sync-err {
  margin: 0;
  font-size: 12px;
  color: var(--cms-danger);
}
</style>
