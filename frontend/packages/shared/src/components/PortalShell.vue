<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ArrowDown, SwitchButton, User } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import { PORTAL_LIST, ROLE_LABELS, getPortalUrl } from '../config/portals';
import type { PortalAuthModule } from '../stores/auth';
import type { PortalKey, PortalRouteDefinition } from '../types/auth';

const props = defineProps<{
  authModule: PortalAuthModule;
  navItems: PortalRouteDefinition[];
}>();

const route = useRoute();
const router = useRouter();
const authStore = props.authModule.useAuthStore();
const portal = props.authModule.portalDescriptor;

const loggingOut = ref(false);

const activePath = computed(() => route.path);

const userRoleText = computed(() => {
  const role = authStore.user?.role;
  return role ? ROLE_LABELS[role] : portal.shortLabel;
});

function handleSwitchPortal(target: string | number | Record<string, unknown>): void {
  const key = String(target) as PortalKey;
  if (key === portal.key) {
    return;
  }
  window.location.assign(getPortalUrl(key));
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
  <div class="cms-shell">
    <header class="cms-shell-header">
      <div class="cms-header-left">
        <span class="cms-brand-mark">教务选课</span>
        <span class="cms-header-title">高校课程与选课管理系统</span>
        <el-tag type="primary" effect="plain" size="small">{{ portal.shortLabel }}</el-tag>
        <slot name="header-context" />
      </div>

      <div class="cms-header-right">
        <el-tag type="success" effect="light" size="small"> 已登录 · {{ userRoleText }} </el-tag>

        <span class="cms-user-identity">
          <el-icon aria-hidden="true"><User /></el-icon>
          <span>{{ authStore.user?.displayName ?? '-' }}</span>
          <span class="cms-user-account cms-mono">({{ authStore.user?.username ?? '-' }})</span>
        </span>

        <el-dropdown trigger="click" @command="handleSwitchPortal">
          <el-button size="small" plain>
            角色切换
            <el-icon class="el-icon--right"><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item
                v-for="item in PORTAL_LIST"
                :key="item.key"
                :command="item.key"
                :disabled="item.key === portal.key"
              >
                <span>{{ item.shortLabel }}</span>
                <span class="cms-dropdown-path cms-mono">{{ item.basePath }}</span>
                <span v-if="item.key === portal.key" class="cms-dropdown-current">当前端</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>

        <el-button size="small" :loading="loggingOut" @click="handleLogout">
          <el-icon aria-hidden="true"><SwitchButton /></el-icon>
          <span>退出登录</span>
        </el-button>
      </div>
    </header>

    <div class="cms-shell-body">
      <aside class="cms-shell-aside" aria-label="功能导航">
        <div class="cms-aside-header">
          <span class="cms-aside-title">{{ portal.label }}</span>
          <span class="cms-aside-path cms-mono">{{ portal.basePath }}</span>
        </div>

        <el-menu :default-active="activePath" router class="cms-aside-menu">
          <el-menu-item v-for="item in props.navItems" :key="item.path" :index="item.path">
            <span>{{ item.title }}</span>
          </el-menu-item>
        </el-menu>
      </aside>

      <main class="cms-shell-main">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.cms-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background-color: var(--cms-bg-canvas);
}

.cms-shell-header {
  min-height: 56px;
  padding: 8px 20px;
  background-color: var(--cms-bg-surface);
  border-bottom: 1px solid var(--cms-border-color);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.cms-header-left,
.cms-header-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.cms-brand-mark {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  background-color: var(--cms-primary);
  color: #ffffff;
  font-size: 12px;
  font-weight: 600;
  border-radius: 3px;
}

.cms-header-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--cms-text-primary);
}

.cms-user-identity {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 13px;
  color: var(--cms-text-primary);
}

.cms-user-account {
  font-size: 12px;
  color: var(--cms-text-muted);
}

.cms-dropdown-path {
  margin-left: 8px;
  font-size: 12px;
  color: var(--cms-text-muted);
}

.cms-dropdown-current {
  margin-left: 8px;
  font-size: 12px;
  color: var(--cms-primary);
  font-weight: 600;
}

.cms-shell-body {
  flex: 1;
  display: flex;
  min-height: 0;
}

.cms-shell-aside {
  width: 224px;
  flex-shrink: 0;
  background-color: var(--cms-bg-surface);
  border-right: 1px solid var(--cms-border-color);
  display: flex;
  flex-direction: column;
}

.cms-aside-header {
  padding: 14px 16px;
  border-bottom: 1px solid var(--cms-border-color);
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cms-aside-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--cms-text-primary);
}

.cms-aside-path {
  font-size: 12px;
  color: var(--cms-text-muted);
}

.cms-aside-menu {
  border-right: none;
  flex: 1;
}

.cms-shell-main {
  flex: 1;
  min-width: 0;
  padding: 20px;
}

@media (max-width: 768px) {
  .cms-shell-body {
    flex-direction: column;
  }

  .cms-shell-aside {
    width: 100%;
    border-right: none;
    border-bottom: 1px solid var(--cms-border-color);
  }
}
</style>
