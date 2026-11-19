<script setup lang="ts">
import { computed, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { DEMO_PASSWORD, PORTAL_LIST, getPortalUrl } from '../config/portals';
import { toApiClientError } from '../http/client';
import { sanitizeRedirectPath } from '../router/createPortalRouter';
import type { PortalAuthModule } from '../stores/auth';
import type { PortalKey } from '../types/auth';

const props = defineProps<{
  authModule: PortalAuthModule;
}>();

const route = useRoute();
const router = useRouter();
const authStore = props.authModule.useAuthStore();
const portal = props.authModule.portalDescriptor;

const formRef = ref<FormInstance>();
const submitting = ref(false);
const errorMessage = ref<string | null>(null);

const form = reactive({
  username: '',
  password: '',
});

const rules: FormRules<typeof form> = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
};

const activeNotice = computed(() => errorMessage.value || authStore.authNotice);
const noticeType = computed(() => (errorMessage.value ? 'error' : 'warning'));

function fillDemoCredentials(): void {
  form.username = portal.sampleUsername;
  form.password = DEMO_PASSWORD;
  errorMessage.value = null;
}

function switchPortal(target: PortalKey): void {
  if (target === portal.key) {
    return;
  }
  window.location.assign(getPortalUrl(target));
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) {
    return;
  }

  const valid = await formRef.value.validate().catch(() => false);
  if (!valid) {
    return;
  }

  submitting.value = true;
  errorMessage.value = null;

  try {
    await authStore.login({
      username: form.username,
      password: form.password,
    });
    ElMessage.success(`已登录${portal.shortLabel}`);
    const target = sanitizeRedirectPath(route.query.redirect, portal.defaultHomePath);
    await router.replace(target);
  } catch (error) {
    const apiError = toApiClientError(error);
    errorMessage.value = apiError.message;
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <div class="cms-login-page">
    <header class="cms-login-topbar">
      <div class="cms-login-brand">
        <span class="cms-brand-mark">教务选课</span>
        <span class="cms-brand-title">高校课程与选课管理系统</span>
        <el-tag type="primary" effect="plain" size="small">{{ portal.shortLabel }}</el-tag>
      </div>

      <nav class="cms-portal-switcher" aria-label="角色入口切换">
        <span class="cms-switcher-label">入口切换：</span>
        <el-button
          v-for="item in PORTAL_LIST"
          :key="item.key"
          size="small"
          :type="item.key === portal.key ? 'primary' : 'default'"
          :plain="item.key !== portal.key"
          :disabled="item.key === portal.key"
          @click="switchPortal(item.key)"
        >
          {{ item.shortLabel }}
        </el-button>
      </nav>
    </header>

    <main class="cms-login-main">
      <section class="cms-login-card" aria-labelledby="login-heading">
        <div class="cms-login-card-header">
          <div>
            <h1 id="login-heading" class="cms-login-title">{{ portal.label }}</h1>
            <p class="cms-login-meta cms-mono">部署路径：{{ portal.basePath }}</p>
          </div>
          <el-tag effect="light" type="info">身份认证</el-tag>
        </div>

        <el-alert
          v-if="activeNotice"
          :title="activeNotice"
          :type="noticeType"
          show-icon
          :closable="false"
          class="cms-login-alert"
        />

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          @submit.prevent="handleSubmit"
        >
          <el-form-item label="用户名" prop="username">
            <el-input
              v-model="form.username"
              autocomplete="username"
              placeholder="请输入账号"
              clearable
            />
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              autocomplete="current-password"
              placeholder="请输入密码"
              show-password
            />
          </el-form-item>

          <el-form-item class="cms-submit-row">
            <el-button
              type="primary"
              native-type="submit"
              :loading="submitting"
              class="cms-submit-button"
            >
              登录{{ portal.shortLabel }}
            </el-button>
          </el-form-item>
        </el-form>

        <div class="cms-demo-box">
          <div class="cms-demo-info">
            <span class="cms-demo-label">样例账号</span>
            <code class="cms-mono">{{ portal.sampleUsername }}</code>
            <span class="cms-demo-sep">/</span>
            <code class="cms-mono">{{ DEMO_PASSWORD }}</code>
          </div>
          <el-button size="small" plain @click="fillDemoCredentials">填入样例</el-button>
        </div>
      </section>
    </main>
  </div>
</template>

<style scoped>
.cms-login-page {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background-color: var(--cms-bg-canvas);
}

.cms-login-topbar {
  min-height: 56px;
  padding: 10px 24px;
  background-color: var(--cms-bg-surface);
  border-bottom: 1px solid var(--cms-border-color);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.cms-login-brand {
  display: flex;
  align-items: center;
  gap: 10px;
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

.cms-brand-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--cms-text-primary);
}

.cms-portal-switcher {
  display: flex;
  align-items: center;
  gap: 8px;
}

.cms-switcher-label {
  font-size: 13px;
  color: var(--cms-text-secondary);
}

.cms-login-main {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px 16px;
}

.cms-login-card {
  width: 100%;
  max-width: 440px;
  background-color: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 6px;
  padding: 24px;
}

.cms-login-card-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 16px;
  margin-bottom: 16px;
  border-bottom: 1px solid var(--cms-border-color);
}

.cms-login-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: var(--cms-text-primary);
}

.cms-login-meta {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--cms-text-muted);
}

.cms-login-alert {
  margin-bottom: 16px;
}

.cms-submit-row {
  margin-top: 8px;
  margin-bottom: 16px;
}

.cms-submit-button {
  width: 100%;
}

.cms-demo-box {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  background-color: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  font-size: 12px;
}

.cms-demo-info {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  color: var(--cms-text-secondary);
}

.cms-demo-label {
  font-weight: 600;
  color: var(--cms-text-primary);
}

.cms-demo-sep {
  color: var(--cms-text-muted);
}
</style>
