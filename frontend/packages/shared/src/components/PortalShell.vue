<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import type { PortalAuthModule } from '../stores/auth';
import type { PortalRouteDefinition } from '../types/auth';
import { providePortal } from '../workspace/usePortal';
import { apiErrorMessage } from '../http/client';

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
      <div class="brand">
        <span class="brand-mark" aria-hidden="true">课</span>
        <div>
          <strong>课程与选课管理系统</strong><small>{{ portal.shortLabel }}</small>
        </div>
      </div>
      <div class="account">
        <span>{{ identity }}</span><button type="button" @click="logout">退出登录</button>
      </div>
    </div>
  </header>
  <div class="portal-frame">
    <div class="term-bar">
      <label
        >当前学期
        <select
          aria-label="当前学期"
          :value="termId ?? ''"
          :disabled="!terms.length"
          @change="selectTerm(Number(($event.target as HTMLSelectElement).value))"
        >
          <option v-if="!terms.length" value="">
            {{ loadingTerms ? '正在读取' : '暂无学期' }}
          </option>
          <option v-for="t in terms" :key="t.id" :value="t.id">{{ t.name }}</option>
        </select>
      </label>
      <span v-if="context && portal.key === 'student'">{{
        context.program || '未配置培养方案'
      }}</span>
      <router-link
        v-if="context && portal.key === 'student' && context.changes"
        :to="{ path: '/timetable', query: { termId } }"
        >未读教学变更 {{ context.changes }}</router-link
      >
      <template v-if="context && portal.key !== 'student'">
        <router-link
          :to="{ path: portal.key === 'admin' ? '/reviews' : '/changes', query: { termId } }"
          >待审变更 {{ context.changes }}</router-link
        >
        <router-link :to="{ path: '/results', query: { termId } }"
          >{{ portal.key === 'admin' ? '待复核成绩' : '待录入或重提成绩' }}
          {{ context.results }}</router-link
        >
      </template>
      <button v-if="contextError" type="button" @click="refreshContext">
        {{ contextError }} · 重新读取
      </button>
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
    <p v-if="logoutError" role="alert">{{ logoutError }}</p>
    <p v-if="termsError" role="alert">
      {{ termsError }} <button type="button" @click="reloadTerms">重新读取学期</button>
    </p>
    <main id="portal-content" tabindex="-1"><router-view /></main>
  </div>
</template>

<style scoped>
.skip {
  position: absolute;
  left: 12px;
  top: -100px;
  z-index: 10;
  background: white;
  padding: 10px;
}
.skip:focus {
  top: 10px;
}
.masthead {
  color: white;
  background: #17384b;
  border-bottom: 3px solid #57aaa0;
}
.masthead-inner,
.portal-frame {
  max-width: 1500px;
  margin: auto;
  padding-inline: clamp(16px, 4vw, 64px);
}
.masthead-inner,
.brand,
.account,
.term-bar,
.sections {
  display: flex;
  align-items: center;
}
.masthead-inner {
  justify-content: space-between;
  min-height: 70px;
  gap: 12px;
}
.brand,
.account {
  gap: 14px;
}
.brand-mark {
  display: grid;
  place-items: center;
  border: 1px solid #7fa6ac;
  border-radius: 6px;
  font: 600 22px serif;
  width: 38px;
  height: 38px;
}
.brand strong {
  display: block;
  font-size: 17px;
  letter-spacing: 0.04em;
}
.brand small {
  color: #b9d1d6;
}
.account button,
.term-bar button {
  border: 0;
  background: transparent;
  color: inherit;
  text-decoration: underline;
  cursor: pointer;
  font: inherit;
}
.term-bar {
  flex-wrap: wrap;
  gap: 12px 22px;
  color: #40596a;
  padding: 18px 0 12px;
}
.term-bar label {
  display: flex;
  gap: 8px;
  align-items: center;
}
.term-bar select {
  font: inherit;
  color: #203e50;
  background: white;
  border: 1px solid #9cabb4;
  border-radius: 4px;
  padding: 5px;
}
.term-bar a {
  color: #225b62;
}
.sections {
  gap: clamp(14px, 3vw, 44px);
  border-bottom: 1px solid #b9c9ce;
  overflow: auto;
}
.sections a {
  color: #40596a;
  text-decoration: none;
  padding: 9px 0 11px;
  white-space: nowrap;
  border-bottom: 3px solid transparent;
  font-weight: 600;
}
.sections a.router-link-active {
  color: #0c5c56;
  border-bottom-color: #08756c;
}
main {
  padding: 22px 0 48px;
  min-width: 0;
}
@media (max-width: 600px) {
  .account {
    gap: 5px;
  }
  .account span {
    display: none;
  }
  .term-bar {
    gap: 7px;
    font-size: 13px;
  }
  .sections {
    gap: 16px;
  }
}
</style>
