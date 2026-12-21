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
import {
  ArrowLeft,
  ArrowRight,
  Calendar,
  DataAnalysis,
  Grid,
  Lock,
  ScaleToOriginal,
} from '@element-plus/icons-vue';
import { createAccountApi } from '../account/api';
import { getPortalUrl } from '../config/portals';
import { toApiClientError } from '../http/client';
import { sanitizeRedirectPath } from '../router/createPortalRouter';
import type { PortalAuthModule } from '../stores/auth';

const props = defineProps<{
  authModule: PortalAuthModule;
}>();

const route = useRoute();
const router = useRouter();
const authStore = props.authModule.useAuthStore();
const portal = props.authModule.portalDescriptor;
const accountApi = createAccountApi(props.authModule.apiClient, portal.key);

const isAdmin = computed(() => portal.key === 'admin');
const adminPortalUrl = computed(() => getPortalUrl('admin'));
const studentPortalUrl = computed(() => getPortalUrl('student'));

const studentHighlights = [
  { icon: DataAnalysis, title: '培养进度实时核算' },
  { icon: Grid, title: '课表冲突与空位直选' },
  { icon: ScaleToOriginal, title: '多教学班横向对比' },
];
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
  <!-- 管理端：居中单栏沉稳后台登录页 -->
  <main v-if="isAdmin" class="login-admin">
    <div class="admin-shell">
      <div class="admin-brand">
        <span class="admin-badge">
          <el-icon><Lock /></el-icon>
          系统管理后台
        </span>
        <p class="admin-system-name">学业规划与选课决策系统</p>
      </div>

      <section class="form-panel admin-panel" aria-labelledby="login-heading">
        <header class="panel-header">
          <h1 id="login-heading">管理员登录</h1>
        </header>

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
          hide-required-asterisk
          @submit.prevent="handleSubmit"
        >
          <el-form-item label="管理员账号 / 邮箱" prop="username">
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
            <span class="aux-note">账号由系统管理员统一分配</span>
          </div>

          <el-form-item class="cms-submit-row">
            <el-button
              type="primary"
              native-type="submit"
              :loading="submitting"
              class="cms-submit-button"
            >
              登录管理后台
            </el-button>
          </el-form-item>
        </el-form>
      </section>

      <footer class="login-footer admin-footer">
        <a :href="studentPortalUrl" class="portal-footnote-link">
          <el-icon><ArrowLeft /></el-icon>
          返回学生选课系统
        </a>
      </footer>
    </div>
  </main>

  <!-- 学生端：左右双栏（左品牌价值，右聚焦登录表单）+ 底部极轻管理后台入口 -->
  <main v-else class="login-student">
    <div class="student-stage">
      <section class="brand-panel">
        <div class="identity">
          <el-icon><Calendar /></el-icon>
          <strong>学业规划与选课决策系统</strong>
        </div>
        <h1>面向培养方案的<br />学业规划与选课平台</h1>

        <ul class="highlights" aria-label="系统核心能力">
          <li v-for="item in studentHighlights" :key="item.title" class="highlight-item">
            <span class="highlight-icon" aria-hidden="true">
              <el-icon><component :is="item.icon" /></el-icon>
            </span>
            <strong>{{ item.title }}</strong>
          </li>
        </ul>
      </section>

      <div class="student-form-col">
        <section class="form-panel" aria-labelledby="login-heading">
          <header class="panel-header">
            <h2 id="login-heading">账号登录</h2>
          </header>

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
            hide-required-asterisk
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
              <router-link to="/register" class="aux-link primary">
                还没有账号？立即注册
              </router-link>
            </div>

            <el-form-item class="cms-submit-row">
              <el-button
                type="primary"
                native-type="submit"
                :loading="submitting"
                class="cms-submit-button"
              >
                登录
              </el-button>
            </el-form-item>
          </el-form>
        </section>

        <footer class="login-footer student-footer">
          <span class="footer-note">系统管理员请访问</span>
          <a :href="adminPortalUrl" class="portal-footnote-link">
            管理后台
            <el-icon><ArrowRight /></el-icon>
          </a>
        </footer>
      </div>
    </div>
  </main>
</template>
<style scoped>
/* === 学生端：左右双栏 === */
.login-student {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 36px 24px;
  background: linear-gradient(
    to right,
    var(--cms-login-bg-left) 0 49%,
    var(--cms-login-bg-right) 49% 100%
  );
}

.student-stage {
  width: 100%;
  display: grid;
  grid-template-columns: minmax(300px, 420px) minmax(320px, 420px);
  gap: clamp(36px, 7vw, 108px);
  justify-content: center;
  align-content: center;
  align-items: start;
}

.student-form-col {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.brand-panel {
  margin-top: -12px;
}

.identity {
  display: flex;
  align-items: center;
  gap: 12px;
  color: var(--cms-login-brand);
  font-size: 16px;
}

.identity > .el-icon {
  width: 38px;
  height: 38px;
  border-radius: 9px;
  background: var(--cms-login-brand);
  color: var(--cms-bg-surface);
  font-size: 22px;
}

.brand-panel h1 {
  margin: 22px 0 24px;
  font-size: 30px;
  line-height: 1.3;
  letter-spacing: -0.01em;
  color: var(--cms-heading-color);
}

.highlights {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 14px;
}

.highlight-item {
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 12px 14px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.68);
  border: 1px solid rgba(174, 200, 203, 0.45);
}

.highlight-icon {
  flex-shrink: 0;
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--cms-primary-soft);
  color: var(--cms-primary);
  display: grid;
  place-items: center;
  font-size: 16px;
}

.highlight-item strong {
  display: block;
  font-size: 14px;
  font-weight: 600;
  color: var(--cms-heading-color);
}

/* === 管理端：居中单栏沉稳后台 === */
.login-admin {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 36px 20px;
  background:
    radial-gradient(circle at 20% 0%, rgba(74, 168, 156, 0.14), transparent 46%),
    linear-gradient(160deg, #102533 0%, #173345 55%, #1d3c4f 100%);
}

.admin-shell {
  width: 100%;
  max-width: 420px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.admin-brand {
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.admin-badge {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 6px 14px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.18);
  color: #e6f2f3;
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.admin-system-name {
  margin: 0;
  font-size: 13px;
  color: var(--cms-masthead-muted);
}

.admin-panel {
  border-color: rgba(255, 255, 255, 0.12);
  box-shadow: 0 20px 48px rgba(7, 19, 28, 0.36);
}

/* === 表单卡片（共享） === */
.form-panel {
  border: 1px solid var(--cms-login-panel-border);
  border-radius: 12px;
  background: var(--cms-bg-surface);
  padding: clamp(26px, 4vw, 40px);
  box-shadow: 0 10px 30px var(--cms-login-shadow);
}

.panel-header {
  margin-bottom: 20px;
}

.form-panel h1,
.form-panel h2 {
  color: var(--cms-heading-color);
  font-size: 22px;
  margin: 0;
  line-height: 1.3;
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
  color: var(--cms-text-muted);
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
  margin: -4px 0 16px;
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

.cms-submit-row {
  margin-bottom: 0;
}

.cms-submit-button {
  width: 100%;
}

.cms-login-alert {
  margin-bottom: 1rem;
}

/* === 底部极轻页脚入口 === */
.login-footer {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
}

.student-footer {
  padding-top: 2px;
  color: var(--cms-text-muted);
}

.footer-note {
  opacity: 0.82;
}

.portal-footnote-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--cms-login-muted);
  text-decoration: none;
  transition: color 0.15s ease;
}

.portal-footnote-link:hover {
  color: var(--cms-primary);
  text-decoration: underline;
}

.admin-footer .portal-footnote-link {
  color: rgba(214, 231, 236, 0.78);
}

.admin-footer .portal-footnote-link:hover {
  color: #ffffff;
}

@media (max-width: 780px) {
  .login-student {
    background: var(--cms-login-bg-mobile);
    padding: 28px 16px 20px;
  }

  .student-stage {
    grid-template-columns: minmax(0, 430px);
    gap: 20px;
    align-content: start;
  }

  .brand-panel {
    margin-top: 0;
  }

  .brand-panel h1 {
    font-size: 22px;
    margin: 14px 0 0;
  }

  .highlights {
    display: none;
  }
}
</style>
