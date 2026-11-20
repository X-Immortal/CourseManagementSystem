<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import {
  ArrowDown,
  Calendar,
  SwitchButton,
  User,
  Reading,
  List,
  Collection,
} from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import { PORTAL_LIST, getPortalUrl } from '../config/portals';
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

const context = ref<{
  termId: number;
  termName: string;
  program: string | null;
  changes: number;
  results: number;
} | null>(null);
let contextRequest = 0;
watch(
  () => [route.path, route.query.termId],
  async () => {
    const current = ++contextRequest;
    try {
      const { data } = await props.authModule.apiClient.get('/workspace-context', {
        params: { termId: route.query.termId || undefined },
      });
      if (current === contextRequest) context.value = data;
    } catch {
      if (current === contextRequest) context.value = null;
    }
  },
  { immediate: true },
);
const loggingOut = ref(false);

const activePath = computed(() => route.path);

const navIcons = [Reading, Calendar, Collection, List];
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
    <header class="masthead">
      <div class="brand">
        <el-icon aria-hidden="true"><Calendar /></el-icon><strong>高校课程与选课管理系统</strong>
      </div>
      <span v-if="context" class="term-context"
        >{{ context.termName
        }}<template v-if="context.program"> · {{ context.program }}</template></span
      >
      <div class="account">
        <span
          ><el-icon aria-hidden="true"><User /></el-icon> {{ authStore.user?.displayName }}</span
        >
        <el-dropdown trigger="click" @command="handleSwitchPortal">
          <el-button text
            >{{ portal.shortLabel }} <el-icon><ArrowDown /></el-icon
          ></el-button>
          <template #dropdown
            ><el-dropdown-menu
              ><el-dropdown-item
                v-for="item in PORTAL_LIST"
                :key="item.key"
                :command="item.key"
                :disabled="item.key === portal.key"
                >{{ item.shortLabel }}</el-dropdown-item
              ></el-dropdown-menu
            ></template
          >
        </el-dropdown>
        <el-button text :loading="loggingOut" @click="handleLogout"
          ><el-icon><SwitchButton /></el-icon>退出登录</el-button
        >
      </div>
    </header>
    <div class="shell-body">
      <nav aria-label="功能导航">
        <router-link
          v-for="(item, i) in props.navItems"
          :key="item.path"
          :to="{ path: item.path, query: route.query.termId ? { termId: route.query.termId } : {} }"
          :aria-current="activePath === item.path ? 'page' : undefined"
        >
          <el-icon aria-hidden="true"><component :is="navIcons[i % navIcons.length]" /></el-icon
          >{{ item.title }}
        </router-link>
      </nav>
      <main>
        <div
          v-if="context && portal.key !== 'student' && route.path === portal.defaultHomePath"
          class="queue"
        >
          <strong>本学期待办</strong>
          <router-link
            :to="{
              path: portal.key === 'admin' ? '/reviews' : '/changes',
              query: { termId: context.termId },
            }"
            >{{ portal.key === 'admin' ? '待审教学变更' : '待审核的申请' }}
            {{ context.changes }}</router-link
          >
          <router-link :to="{ path: '/results', query: { termId: context.termId } }"
            >{{ portal.key === 'admin' ? '待确认成绩' : '待录入或提交成绩' }}
            {{ context.results }}</router-link
          >
        </div>
        <router-view />
      </main>
    </div>
  </div>
</template>
<style scoped>
.term-context {
  color: #566b7b;
  font-size: 13px;
  margin-right: auto;
}
.queue {
  display: flex;
  gap: 16px;
  align-items: center;
  flex-wrap: wrap;
  margin-bottom: 14px;
  padding: 10px 14px;
  background: #eef4f8;
  border-left: 3px solid #456e8b;
}
.queue a {
  color: #214b6b;
}
.cms-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: #f5f7fa;
}
.masthead {
  min-height: 60px;
  padding: 10px 24px;
  background: #fff;
  border-bottom: 1px solid #dbe3eb;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.brand,
.account,
.account > span {
  display: flex;
  align-items: center;
  gap: 8px;
}
.brand {
  font-size: 17px;
  color: #142e49;
  letter-spacing: 0.04em;
}
.brand > .el-icon {
  width: 34px;
  height: 34px;
  background: #214765;
  color: white;
  border-radius: 8px;
  font-size: 21px;
}
.account {
  color: #344c62;
  font-size: 14px;
}
.account .el-button {
  margin-left: 0;
}
.shell-body {
  display: flex;
  flex: 1;
  min-width: 0;
}
nav {
  width: 174px;
  flex-shrink: 0;
  background: #193852;
  padding: 24px 10px;
  display: flex;
  flex-direction: column;
  gap: 5px;
}
nav a {
  color: #d9e5ed;
  text-decoration: none;
  padding: 11px 12px;
  border-radius: 5px;
  display: flex;
  align-items: center;
  gap: 9px;
  font-weight: 500;
}
nav a:hover {
  background: #264962;
}
nav a.router-link-active {
  background: #355b77;
  color: white;
  box-shadow: inset 3px 0 #b9dfdb;
}
main {
  min-width: 0;
  flex: 1;
  padding: clamp(14px, 2vw, 32px);
}
@media (max-width: 900px) {
  .shell-body {
    flex-direction: column;
  }
  nav {
    width: 100%;
    flex-direction: row;
    overflow-x: auto;
    padding: 5px 10px;
    gap: 3px;
  }
  nav a {
    white-space: nowrap;
    padding: 8px 10px;
  }
  nav a.router-link-active {
    box-shadow: inset 0 -2px #b9dfdb;
  }
  .masthead {
    padding: 8px 14px;
  }
}
</style>
