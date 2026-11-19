<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { Refresh } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import { ROLE_LABELS } from '../config/portals';
import { toApiClientError } from '../http/client';
import type { PortalAuthModule } from '../stores/auth';

const props = defineProps<{
  authModule: PortalAuthModule;
}>();

const route = useRoute();
const router = useRouter();
const authStore = props.authModule.useAuthStore();
const portal = props.authModule.portalDescriptor;

const refreshing = ref(false);
const loggingOut = ref(false);
const refreshError = ref<string | null>(null);

const pageTitle = computed(() =>
  typeof route.meta.title === 'string' ? route.meta.title : portal.label,
);

const pageSummary = computed(() =>
  typeof route.meta.summary === 'string'
    ? route.meta.summary
    : '当前路由已保留为后续业务切片的接入扩展点。',
);

const tokenStatusText = computed(() =>
  authStore.accessToken
    ? `已持有（仅存内存，长度 ${authStore.accessToken.length} 字符）`
    : '未持有',
);

const roleLabel = computed(() => {
  const role = authStore.user?.role;
  return role ? `${ROLE_LABELS[role]} (${role})` : '-';
});

async function handleManualRefresh(): Promise<void> {
  refreshing.value = true;
  refreshError.value = null;

  try {
    await authStore.refresh();
    ElMessage.success('访问令牌已通过刷新接口更新');
  } catch (error) {
    const apiError = toApiClientError(error);
    refreshError.value = apiError.message;
  } finally {
    refreshing.value = false;
  }
}

async function handleLogout(): Promise<void> {
  if (loggingOut.value) {
    return;
  }
  loggingOut.value = true;
  try {
    await authStore.logout();
    ElMessage.success('已退出登录');
    await router.replace({ name: 'login' });
  } finally {
    loggingOut.value = false;
  }
}
</script>

<template>
  <div class="cms-page-container">
    <section class="cms-panel">
      <div class="cms-panel-header">
        <div>
          <h1 class="cms-panel-title">{{ pageTitle }}</h1>
          <p class="cms-panel-subtitle">{{ pageSummary }}</p>
        </div>
        <el-tag type="info" effect="plain">路由扩展点</el-tag>
      </div>

      <el-alert
        type="info"
        show-icon
        :closable="false"
        title="当前切片仅包含三端公共底座与真实身份认证；业务数据与课表模块将在后续切片接入。"
        class="cms-panel-alert"
      />

      <el-alert
        v-if="refreshError"
        type="error"
        show-icon
        :closable="false"
        :title="refreshError"
        class="cms-panel-alert"
      />

      <el-descriptions :column="2" border class="cms-session-table">
        <el-descriptions-item label="当前端与部署路径">
          <span>{{ portal.label }}</span>
          <code class="cms-mono cms-inline-code">{{ portal.basePath }}</code>
        </el-descriptions-item>

        <el-descriptions-item label="当前路由路径">
          <code class="cms-mono">{{ route.fullPath }}</code>
        </el-descriptions-item>

        <el-descriptions-item label="当前登录用户">
          <span>{{ authStore.user?.displayName ?? '-' }}</span>
          <span class="cms-mono cms-inline-code">
            ({{ authStore.user?.username ?? '-' }} · ID: {{ authStore.user?.id ?? '-' }})
          </span>
        </el-descriptions-item>

        <el-descriptions-item label="账号角色">
          <span class="cms-mono">{{ roleLabel }}</span>
        </el-descriptions-item>

        <el-descriptions-item label="Access Token 状态">
          <span class="cms-tabular">{{ tokenStatusText }}</span>
        </el-descriptions-item>

        <el-descriptions-item label="刷新次数与最近同步">
          <span class="cms-tabular">
            {{ authStore.refreshCount }} 次
            <template v-if="authStore.lastRefreshedAt">
              （{{ authStore.lastRefreshedAt }}）
            </template>
          </span>
        </el-descriptions-item>
      </el-descriptions>

      <div class="cms-panel-actions">
        <el-button type="primary" plain :loading="refreshing" @click="handleManualRefresh">
          <el-icon aria-hidden="true"><Refresh /></el-icon>
          <span>刷新访问令牌 (POST /api/auth/{{ portal.key }}/refresh)</span>
        </el-button>

        <el-button :loading="loggingOut" @click="handleLogout">
          注销会话 (POST /api/auth/{{ portal.key }}/logout)
        </el-button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.cms-page-container {
  max-width: 1080px;
}

.cms-panel {
  background-color: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 6px;
  padding: 20px;
}

.cms-panel-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--cms-border-color);
}

.cms-panel-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: var(--cms-text-primary);
}

.cms-panel-subtitle {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--cms-text-secondary);
}

.cms-panel-alert {
  margin-bottom: 16px;
}

.cms-session-table {
  margin-bottom: 16px;
}

.cms-inline-code {
  margin-left: 6px;
  color: var(--cms-text-secondary);
}

.cms-panel-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
</style>
