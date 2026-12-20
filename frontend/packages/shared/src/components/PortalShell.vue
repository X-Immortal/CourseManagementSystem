<script setup lang="ts">
import {
  ElButton,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElOption,
  ElSelect,
} from 'element-plus';
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import type { PortalAuthModule } from '../stores/auth';
import type { PortalRouteDefinition } from '../types/auth';
import { providePortal } from '../workspace/usePortal';
import { apiErrorMessage } from '../http/client';
import SchoolSyncBar from '../school/SchoolSyncBar.vue';

const props = defineProps<{ authModule: PortalAuthModule; navItems: PortalRouteDefinition[] }>();
const route = useRoute();
const router = useRouter();
const portal = props.authModule.portalDescriptor;
const auth = props.authModule.useAuthStore();
const {
  terms,
  termId,
  selectTerm,
  reloadTerms,
  loadingTerms,
  termsError,
  context,
  contextError,
  refreshContext,
} = providePortal(props.authModule);
const logoutError = ref('');
const identity = computed(() => auth.user?.displayName ?? '');
const currentTerm = computed(
  () => terms.value.find((t) => t.id === termId.value) ?? terms.value[0] ?? null,
);

function formatWindowTime(iso?: string) {
  if (!iso) return '';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '';
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

const termWindow = computed(() => {
  const t = currentTerm.value;
  if (!t) return null;
  const opens = t.enrollmentOpens ? Date.parse(t.enrollmentOpens) : Number.NaN;
  const closes = t.enrollmentCloses ? Date.parse(t.enrollmentCloses) : Number.NaN;
  const now = Date.now();
  let state: 'open' | 'upcoming' | 'closed' = 'open';
  let label = '选课中';
  if (!Number.isNaN(opens) && now < opens) {
    state = 'upcoming';
    label = '未开放';
  } else if (!Number.isNaN(closes) && now >= closes) {
    state = 'closed';
    label = '已截选';
  }
  const range =
    t.enrollmentOpens && t.enrollmentCloses
      ? `选课窗口：${formatWindowTime(t.enrollmentOpens)} 至 ${formatWindowTime(t.enrollmentCloses)} · `
      : '';
  return {
    state,
    label,
    tooltip: `${range}历史修读记录请至「培养进度」查看`,
  };
});

function handleTermChange(value: unknown) {
  if (typeof value === 'number') void selectTerm(value);
}

function handleAccountCommand(command: string) {
  if (command === 'profile') {
    void router.push({
      path: '/account',
      query: { ...(termId.value ? { termId: termId.value } : {}), tab: 'profile' },
    });
  } else if (command === 'security') {
    void router.push({
      path: '/account',
      query: { ...(termId.value ? { termId: termId.value } : {}), tab: 'security' },
    });
  } else if (command === 'activity') {
    void router.push({
      path: '/account',
      query: { ...(termId.value ? { termId: termId.value } : {}), tab: 'activity' },
    });
  } else if (command === 'logout') {
    void logout();
  }
}

async function logout() {
  try {
    await auth.logout();
    await router.replace('/login');
  } catch (error) {
    logoutError.value = apiErrorMessage(error);
  }
}
</script>

<template>
  <a class="skip" href="#portal-content">跳至工作区</a>
  <header class="masthead">
    <div class="masthead-inner">
      <div class="masthead-left">
        <div class="brand">
          <span class="brand-mark" aria-hidden="true">课</span>
          <strong>选课系统</strong>
          <span class="brand-role">{{ portal.shortLabel }}</span>
        </div>
        <nav class="sections" :aria-label="portal.shortLabel + '导航'">
          <router-link
            v-for="item in navItems"
            :key="item.name"
            :to="{ path: item.path, query: termId ? { termId } : {} }"
            :aria-current="route.name === item.name ? 'page' : undefined"
            >{{ item.title }}</router-link
          >
        </nav>
      </div>
      <div class="masthead-right">
        <router-link
          v-if="context && portal.key === 'student' && context.changes"
          class="masthead-badge"
          :to="{ path: '/timetable', query: { termId } }"
          >变更 {{ context.changes }}</router-link
        >
        <div
          v-if="portal.key === 'student'"
          class="term-pill"
          :class="termWindow?.state"
          :title="termWindow?.tooltip"
          aria-label="当前学期"
        >
          <template v-if="currentTerm">
            <i class="term-pill-dot" aria-hidden="true" />
            <span class="term-pill-name">{{ currentTerm.name }}</span>
            <span v-if="termWindow" class="term-pill-sep" aria-hidden="true">·</span>
            <span v-if="termWindow" class="term-pill-state">{{ termWindow.label }}</span>
          </template>
          <span v-else class="term-pill-name">{{ loadingTerms ? '读取学期…' : '暂无学期' }}</span>
        </div>
        <el-select
          v-else
          aria-label="当前学期"
          class="term-select"
          size="small"
          :model-value="termId ?? undefined"
          :disabled="!terms.length"
          :placeholder="loadingTerms ? '读取学期…' : '暂无学期'"
          @change="handleTermChange"
        >
          <el-option v-for="t in terms" :key="t.id" :label="t.name" :value="t.id" />
        </el-select>
        <SchoolSyncBar v-if="portal.key === 'student'" />
        <div class="account">
          <el-dropdown trigger="click" @command="handleAccountCommand">
            <button type="button" class="account-trigger">
              <span class="account-name">{{ identity }}</span>
              <span class="account-caret" aria-hidden="true">▾</span>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item disabled>
                  {{ auth.user?.username }} · {{ portal.shortLabel }}
                </el-dropdown-item>
                <el-dropdown-item divided command="profile">个人资料</el-dropdown-item>
                <el-dropdown-item command="security">修改密码与安全</el-dropdown-item>
                <el-dropdown-item v-if="portal.key === 'student'" command="activity">
                  操作记录
                </el-dropdown-item>
                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </div>
    </div>
  </header>
  <div class="portal-frame">
    <p
      v-if="auth.user?.mustChangePassword && route.name !== 'account'"
      class="shell-warn"
      role="status"
    >
      当前使用初始或重置后的临时密码，请先前往
      <router-link :to="{ path: '/account', query: { tab: 'security', force: '1' } }"
        >个人中心修改密码</router-link
      >。
    </p>
    <p v-if="logoutError" class="shell-alert" role="alert">{{ logoutError }}</p>
    <p v-if="termsError" class="shell-alert" role="alert">
      {{ termsError }} <el-button link @click="reloadTerms">重新读取学期</el-button>
    </p>
    <p v-if="contextError" class="shell-alert" role="alert">
      {{ contextError }} <el-button link @click="refreshContext">重新读取</el-button>
    </p>
    <main id="portal-content" tabindex="-1"><router-view /></main>
  </div>
</template>

<style scoped>
.skip {
  position: absolute;
  left: 12px;
  top: -100px;
  z-index: 30;
  background: var(--cms-bg-surface);
  padding: 8px 12px;
  border-radius: 4px;
}
.skip:focus {
  top: 8px;
}
.masthead {
  position: sticky;
  top: 0;
  z-index: 20;
  color: #f1f5f9;
  background: var(--cms-masthead-bg);
  border-bottom: 2px solid var(--cms-masthead-accent);
}
.masthead-inner,
.portal-frame {
  max-width: 1480px;
  margin: 0 auto;
  padding-inline: clamp(12px, 2.2vw, 28px);
}
.masthead-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 52px;
  gap: 12px;
}
.masthead-left,
.masthead-right,
.brand,
.account,
.sections {
  display: flex;
  align-items: center;
}
.masthead-left {
  gap: 20px;
  min-width: 0;
}
.masthead-right {
  gap: 10px;
  flex-shrink: 0;
}
.brand {
  gap: 8px;
  flex-shrink: 0;
}
.brand-mark {
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  border-radius: 6px;
  border: 1px solid var(--cms-masthead-border);
  background: var(--cms-masthead-surface);
  font: 600 15px serif;
  color: #ffffff;
}
.brand strong {
  font-size: 15px;
  letter-spacing: 0.03em;
  color: #ffffff;
  white-space: nowrap;
}
.brand-role {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--cms-masthead-surface);
  color: var(--cms-masthead-muted);
  white-space: nowrap;
}
.sections {
  gap: 4px;
  overflow-x: auto;
  scrollbar-width: none;
}
.sections::-webkit-scrollbar {
  display: none;
}
.sections a {
  position: relative;
  color: var(--cms-masthead-muted);
  text-decoration: none;
  padding: 6px 11px;
  border-radius: 6px;
  font-size: 13.5px;
  font-weight: 500;
  white-space: nowrap;
  transition:
    color 0.15s ease,
    background-color 0.15s ease;
}
.sections a:hover {
  color: #ffffff;
  background: var(--cms-masthead-surface);
}
.sections a.router-link-active {
  color: #ffffff;
  font-weight: 600;
  background: rgba(74, 168, 156, 0.24);
}
.masthead-badge {
  font-size: 12px;
  padding: 3px 8px;
  border-radius: 999px;
  background: rgba(251, 191, 36, 0.2);
  color: #fde68a;
  text-decoration: none;
  white-space: nowrap;
}
.masthead-badge:hover {
  background: rgba(251, 191, 36, 0.3);
}
.term-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 11px;
  border-radius: 999px;
  background: var(--cms-masthead-surface);
  border: 1px solid var(--cms-masthead-border);
  color: #e6f2f5;
  font-size: 12.5px;
  line-height: 1.3;
  white-space: nowrap;
}
.term-pill-dot {
  display: inline-block;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #34d399;
  box-shadow: 0 0 0 2px rgba(52, 211, 153, 0.24);
  flex-shrink: 0;
}
.term-pill.upcoming .term-pill-dot {
  background: #fbbf24;
  box-shadow: 0 0 0 2px rgba(251, 191, 36, 0.24);
}
.term-pill.closed .term-pill-dot {
  background: #94a3b8;
  box-shadow: none;
}
.term-pill-name {
  font-weight: 500;
}
.term-pill-sep {
  opacity: 0.55;
}
.term-pill-state {
  font-weight: 600;
  color: #a7f3d0;
}
.term-pill.upcoming .term-pill-state {
  color: #fde68a;
}
.term-pill.closed .term-pill-state {
  color: #cbd5e1;
}
.term-select {
  width: 174px;
}
.term-select :deep(.el-select__wrapper) {
  background: var(--cms-masthead-surface);
  box-shadow: 0 0 0 1px var(--cms-masthead-border) inset;
  color: #f1f5f9;
  min-height: 30px;
}
.term-select :deep(.el-select__wrapper:hover) {
  background: var(--cms-masthead-surface-hover);
}
.term-select :deep(.el-select__selected-item),
.term-select :deep(.el-select__placeholder),
.term-select :deep(.el-select__caret) {
  color: #e6f2f5;
  font-size: 12.5px;
}
.account {
  gap: 10px;
  padding-left: 8px;
  border-left: 1px solid var(--cms-masthead-border);
  font-size: 13px;
}
.account-trigger {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  background: transparent;
  border: 0;
  color: #e2eef2;
  font: inherit;
  cursor: pointer;
  padding: 4px 6px;
  border-radius: 6px;
}
.account-trigger:hover,
.account-trigger:focus-visible {
  background: var(--cms-masthead-surface);
  color: #ffffff;
}
.account-name {
  color: inherit;
  white-space: nowrap;
}
.account-caret {
  font-size: 11px;
  opacity: 0.85;
}
.shell-warn {
  margin: 10px 0 0;
  padding: 8px 12px;
  border-radius: 6px;
  background: #fef3c7;
  color: #92400e;
  font-size: 13px;
}
.shell-warn a {
  color: inherit;
  font-weight: 600;
}
.shell-alert {
  margin: 10px 0 0;
  padding: 8px 12px;
  border-radius: 6px;
  background: var(--cms-danger-bg);
  color: var(--cms-danger);
  font-size: 13px;
}
main {
  padding: 14px 0 36px;
  min-width: 0;
}
@media (max-width: 1024px) {
  .masthead-inner {
    flex-wrap: wrap;
    padding-block: 6px;
    gap: 6px 10px;
  }
  .masthead-left {
    width: 100%;
    justify-content: space-between;
  }
  .masthead-right {
    width: 100%;
    justify-content: flex-end;
  }
}
@media (max-width: 600px) {
  .brand-role,
  .account-name {
    display: none;
  }
  .term-pill {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 4px 11px;
    border-radius: 999px;
    background: var(--cms-masthead-surface);
    border: 1px solid var(--cms-masthead-border);
    color: #e6f2f5;
    font-size: 12.5px;
    line-height: 1.3;
    white-space: nowrap;
  }
  .term-pill-dot {
    display: inline-block;
    width: 7px;
    height: 7px;
    border-radius: 50%;
    background: #34d399;
    box-shadow: 0 0 0 2px rgba(52, 211, 153, 0.24);
    flex-shrink: 0;
  }
  .term-pill.upcoming .term-pill-dot {
    background: #fbbf24;
    box-shadow: 0 0 0 2px rgba(251, 191, 36, 0.24);
  }
  .term-pill.closed .term-pill-dot {
    background: #94a3b8;
    box-shadow: none;
  }
  .term-pill-name {
    font-weight: 500;
  }
  .term-pill-sep {
    opacity: 0.55;
  }
  .term-pill-state {
    font-weight: 600;
    color: #a7f3d0;
  }
  .term-pill.upcoming .term-pill-state {
    color: #fde68a;
  }
  .term-pill.closed .term-pill-state {
    color: #cbd5e1;
  }
  .term-select {
    width: 150px;
  }
}
</style>
