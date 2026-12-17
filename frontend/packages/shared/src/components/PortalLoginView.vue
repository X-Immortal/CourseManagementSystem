<script setup lang="ts">
import {
  ElAlert,
  ElButton,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  type FormInstance,
  type FormRules,
} from 'element-plus';
import { computed, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { Calendar, Reading, Notebook, Setting, ArrowRight } from '@element-plus/icons-vue';
import { createAccountApi } from '../account/api';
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
const accountApi = createAccountApi(props.authModule.apiClient, portal.key);

const portalIcons = { student: Reading, teacher: Notebook, admin: Setting };
const portalTasks = {
  student: '查询课程、选退课与培养进度',
  teacher: '维护教学班、课时与修读结果',
  admin: '组织学期开课、选课与教务审核',
};
const formRef = ref<FormInstance>();
const submitting = ref(false);
const errorMessage = ref<string | null>(null);
const captchaRequired = ref(false);
const captchaImage = ref('');
const captchaId = ref('');
const loadingCaptcha = ref(false);

const form = reactive({
  username: '',
  password: '',
  captchaCode: '',
});

const rules: FormRules<typeof form> = {
  username: [{ required: true, message: '请输入账号或邮箱', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  captchaCode: [
    {
      validator: (_rule, value, callback) => {
        if (captchaRequired.value && !String(value || '').trim()) {
          callback(new Error('请输入图形验证码'));
          return;
        }
        callback();
      },
      trigger: 'blur',
    },
  ],
};

const activeNotice = computed(() => errorMessage.value || authStore.authNotice);
const noticeType = computed(() => (errorMessage.value ? 'error' : 'warning'));

async function refreshCaptcha(): Promise<void> {
  loadingCaptcha.value = true;
  try {
    const res = await accountApi.fetchCaptcha();
    captchaId.value = res.captchaId;
    captchaImage.value = res.imageDataUrl;
    form.captchaCode = '';
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loadingCaptcha.value = false;
  }
}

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
    const session = await authStore.login({
      username: form.username,
      password: form.password,
      ...(captchaRequired.value
        ? { captchaId: captchaId.value, captchaCode: form.captchaCode }
        : {}),
    });
    if (session.user.mustChangePassword) {
      await router.replace({ path: '/account', query: { tab: 'security', force: '1' } });
      return;
    }
    const target = sanitizeRedirectPath(route.query.redirect, portal.defaultHomePath);
    await router.replace(target);
  } catch (error) {
    const apiError = toApiClientError(error);
    errorMessage.value = apiError.message;
    if (apiError.problemDetail?.captchaRequired) {
      captchaRequired.value = true;
      await refreshCaptcha();
    }
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <main class="login">
    <section class="entry">
      <div class="identity">
        <el-icon><Calendar /></el-icon><strong>高校课程与选课管理系统</strong>
      </div>
      <h1>选择登录身份</h1>
      <nav aria-label="角色入口切换">
        <el-button
          v-for="item in PORTAL_LIST"
          :key="item.key"
          text
          :aria-current="item.key === portal.key ? 'page' : undefined"
          class="portal-switch-btn"
          :class="{ selected: item.key === portal.key }"
          @click="switchPortal(item.key)"
        >
          <el-icon><component :is="portalIcons[item.key]" /></el-icon>
          <span
            ><b>{{ item.shortLabel }}</b
            ><small>{{ portalTasks[item.key] }}</small></span
          ><el-icon><ArrowRight /></el-icon>
        </el-button>
      </nav>
    </section>
    <section class="form-panel" aria-labelledby="login-heading">
      <h2 id="login-heading">{{ portal.shortLabel }}登录</h2>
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
        <el-form-item label="用户名 / 邮箱" prop="username">
          <el-input
            v-model="form.username"
            autocomplete="username"
            placeholder="请输入账号或绑定邮箱"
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

        <el-form-item v-if="captchaRequired" label="图形验证码" prop="captchaCode">
          <div class="captcha-row">
            <el-input
              v-model="form.captchaCode"
              placeholder="请输入右侧验证码"
              maxlength="8"
              autocomplete="off"
            />
            <button
              type="button"
              class="captcha-img-btn"
              :disabled="loadingCaptcha"
              title="点击刷新验证码"
              @click="refreshCaptcha"
            >
              <img v-if="captchaImage" :src="captchaImage" alt="图形验证码" />
              <span v-else>加载中…</span>
            </button>
          </div>
        </el-form-item>

        <div class="aux-links">
          <router-link to="/forgot-password" class="aux-link">忘记密码？</router-link>
          <router-link v-if="portal.key === 'student'" to="/register" class="aux-link primary">
            还没有账号？立即注册
          </router-link>
          <span v-else class="aux-note">账号由教务管理员分配</span>
        </div>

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

      <div class="demo">
        <div>
          <strong>演示账号</strong><br /><code>{{ portal.sampleUsername }}</code>
        </div>
        <el-button plain @click="fillDemoCredentials">填入样例</el-button>
      </div>
    </section>
  </main>
</template>
<style scoped>
.login {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(300px, 380px) minmax(310px, 415px);
  gap: clamp(36px, 7vw, 110px);
  justify-content: center;
  align-content: center;
  align-items: center;
  padding: 48px 24px;
  background: linear-gradient(
    to right,
    var(--cms-login-bg-left) 0 49%,
    var(--cms-login-bg-right) 49% 100%
  );
}
.identity {
  display: flex;
  align-items: center;
  gap: 12px;
  color: var(--cms-login-brand);
}
.identity > .el-icon {
  width: 39px;
  height: 39px;
  border-radius: 9px;
  background: var(--cms-login-brand);
  color: var(--cms-bg-surface);
  font-size: 24px;
}
h1 {
  margin: 32px 0 16px;
  font-size: 30px;
  color: var(--cms-heading-color);
}
nav {
  display: grid;
  gap: 8px;
}
.portal-switch-btn {
  height: auto;
  margin-left: 0;
  justify-content: flex-start;
  font: inherit;
  text-align: left;
  border: 1px solid transparent;
  padding: 13px 16px;
  color: var(--cms-login-nav-text);
  border-radius: 8px;
  background: transparent;
}
.portal-switch-btn :deep(> span) {
  width: 100%;
  display: flex;
  gap: 15px;
  align-items: center;
}
.portal-switch-btn.selected {
  border-color: var(--cms-login-nav-border);
  background: var(--cms-bg-surface);
}
.portal-switch-btn:hover {
  background: var(--cms-bg-surface);
}
.portal-switch-btn .el-icon {
  font-size: 19px;
}
.portal-switch-btn .el-icon:last-child {
  margin-left: auto;
}
nav small {
  display: block;
  color: var(--cms-login-muted);
  margin-top: 2px;
}
.form-panel {
  border: 1px solid var(--cms-login-panel-border);
  border-radius: 12px;
  background: var(--cms-bg-surface);
  padding: clamp(25px, 4vw, 45px);
  box-shadow: 0 10px 30px var(--cms-login-shadow);
}
.form-panel h2 {
  color: var(--cms-heading-color);
  font-size: 24px;
  margin: 0 0 24px;
}
.captcha-row {
  display: flex;
  gap: 10px;
  width: 100%;
  align-items: center;
}
.captcha-img-btn {
  flex-shrink: 0;
  padding: 0;
  width: 120px;
  height: 40px;
  border: 1px solid var(--cms-border-color);
  border-radius: 6px;
  background: #f8fafc;
  cursor: pointer;
  overflow: hidden;
  display: grid;
  place-items: center;
  font-size: 12px;
  color: var(--cms-muted);
}
.captcha-img-btn img {
  width: 100%;
  height: 100%;
  display: block;
}
.aux-links {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: -4px 0 14px;
  font-size: 13px;
}
.aux-link {
  color: var(--cms-nav-text);
  text-decoration: none;
}
.aux-link:hover {
  text-decoration: underline;
}
.aux-link.primary {
  color: var(--cms-primary, #0f766e);
  font-weight: 500;
}
.aux-note {
  color: var(--cms-login-muted);
  font-size: 12px;
}
.cms-submit-button {
  width: 100%;
}
.cms-login-alert {
  margin-bottom: 1rem;
}
.demo {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  border-top: 1px solid var(--cms-border-color);
  padding-top: 17px;
  color: var(--cms-nav-text);
}
@media (max-width: 720px) {
  .login {
    grid-template-columns: minmax(0, 430px);
    background: var(--cms-login-bg-mobile);
    gap: 18px;
    align-content: start;
    padding: 28px 16px;
  }
  .entry h1 {
    font-size: 20px;
    margin: 18px 0 8px;
  }
  nav {
    display: flex;
  }
  .portal-switch-btn {
    padding: 9px;
    flex: 1;
    justify-content: center;
  }
  .portal-switch-btn :deep(> span) {
    gap: 5px;
    justify-content: center;
  }
  nav small,
  .portal-switch-btn .el-icon:last-child {
    display: none;
  }
}
</style>
