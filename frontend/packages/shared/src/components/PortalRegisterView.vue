<script setup lang="ts">
import {
  ElAlert,
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  ElOption,
  ElSelect,
  type FormInstance,
  type FormRules,
  type InputInstance,
} from 'element-plus';
import { Calendar } from '@element-plus/icons-vue';
import { nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { createAccountApi } from '../account/api';
import { toApiClientError } from '../http/client';
import type { PortalAuthModule } from '../stores/auth';

const props = defineProps<{
  authModule: PortalAuthModule;
}>();

const router = useRouter();
const authStore = props.authModule.useAuthStore();
const portal = props.authModule.portalDescriptor;
const accountApi = createAccountApi(props.authModule.apiClient, portal.key);

const formRef = ref<FormInstance>();
const emailCodeInputRef = ref<InputInstance>();
const captchaInputRef = ref<InputInstance>();
const submitting = ref(false);
const sendingCode = ref(false);
const loadingCaptcha = ref(false);
const captchaDialogVisible = ref(false);
const captchaDialogError = ref<string | null>(null);
const errorMessage = ref<string | null>(null);
const infoMessage = ref<string | null>(null);
const captchaId = ref('');
const captchaImage = ref('');
const cooldown = ref(0);
const majors = ref<string[]>([]);
const entryYears = ref<number[]>([]);
let timer: ReturnType<typeof setInterval> | null = null;

const form = reactive({
  username: '',
  displayName: '',
  email: '',
  captchaCode: '',
  emailCode: '',
  password: '',
  confirmPassword: '',
  major: '',
  entryYear: undefined as number | undefined,
  phone: '',
  website: '',
});

const rules: FormRules<typeof form> = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    {
      pattern: /^[a-zA-Z0-9_-]{4,32}$/,
      message: '需为 4–32 位字母、数字、下划线或短横线',
      trigger: 'blur',
    },
  ],
  displayName: [
    { required: true, message: '请输入姓名或昵称', trigger: 'blur' },
    { max: 50, message: '不能超过 50 个字符', trigger: 'blur' },
  ],
  email: [
    { required: true, message: '请输入邮箱地址', trigger: 'blur' },
    { type: 'email', message: '请输入有效的邮箱地址', trigger: 'blur' },
  ],
  emailCode: [
    { required: true, message: '请输入 6 位邮箱验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码应为 6 位数字', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请设置密码', trigger: 'blur' },
    { min: 8, max: 120, message: '密码长度需在 8–120 位之间', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        const str = String(value || '');
        if (!/[A-Za-z]/.test(str) || !/\d/.test(str)) {
          callback(new Error('密码需同时包含字母和数字'));
          return;
        }
        callback();
      },
      trigger: 'blur',
    },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.password) {
          callback(new Error('两次输入的密码不一致'));
          return;
        }
        callback();
      },
      trigger: 'blur',
    },
  ],
};

function startCooldown(seconds: number): void {
  if (timer) clearInterval(timer);
  cooldown.value = seconds;
  timer = setInterval(() => {
    if (cooldown.value <= 1) {
      cooldown.value = 0;
      if (timer) {
        clearInterval(timer);
        timer = null;
      }
    } else {
      cooldown.value -= 1;
    }
  }, 1000);
}

async function refreshCaptcha(): Promise<void> {
  loadingCaptcha.value = true;
  try {
    const res = await accountApi.fetchCaptcha();
    captchaId.value = res.captchaId;
    captchaImage.value = res.imageDataUrl;
    form.captchaCode = '';
    await nextTick();
    captchaInputRef.value?.focus();
  } catch (error) {
    captchaDialogError.value = toApiClientError(error).message;
  } finally {
    loadingCaptcha.value = false;
  }
}

function resetCaptchaDialog(): void {
  captchaDialogVisible.value = false;
  captchaDialogError.value = null;
  captchaId.value = '';
  captchaImage.value = '';
  form.captchaCode = '';
}

async function openCaptchaDialog(): Promise<void> {
  errorMessage.value = null;
  infoMessage.value = null;
  if (!form.email.trim()) {
    errorMessage.value = '请先输入邮箱地址';
    return;
  }
  const emailValid = await formRef.value
    ?.validateField('email')
    .then(() => true)
    .catch(() => false);
  if (emailValid === false) return;

  captchaDialogError.value = null;
  captchaDialogVisible.value = true;
  await refreshCaptcha();
}

async function confirmCaptchaAndSend(): Promise<void> {
  captchaDialogError.value = null;
  if (!form.captchaCode.trim()) {
    captchaDialogError.value = '请输入图形验证码';
    return;
  }
  sendingCode.value = true;
  try {
    const res = await accountApi.sendEmailCode({
      scene: 'REGISTER',
      email: form.email.trim(),
      captchaId: captchaId.value,
      captchaCode: form.captchaCode.trim(),
    });
    startCooldown(res.cooldownSeconds || 60);
    infoMessage.value = res.devCode
      ? `验证码已发送（开发模式验证码：${res.devCode}）`
      : '验证码已发送至邮箱，请查收（10 分钟内有效）';
    resetCaptchaDialog();
    await nextTick();
    emailCodeInputRef.value?.focus();
  } catch (error) {
    const message = toApiClientError(error).message;
    if (message.includes('图形验证码')) {
      captchaDialogError.value = message;
      await refreshCaptcha();
    } else {
      resetCaptchaDialog();
      errorMessage.value = message;
    }
  } finally {
    sendingCode.value = false;
  }
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) return;
  const valid = await formRef.value.validate().catch(() => false);
  if (!valid) return;

  submitting.value = true;
  errorMessage.value = null;
  try {
    await authStore.register({
      username: form.username.trim(),
      displayName: form.displayName.trim(),
      email: form.email.trim(),
      emailCode: form.emailCode.trim(),
      password: form.password,
      major: form.major.trim() || undefined,
      entryYear: form.entryYear ?? null,
      phone: form.phone.trim() || undefined,
      website: form.website || undefined,
    });
    await router.replace(portal.defaultHomePath);
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    submitting.value = false;
  }
}

onMounted(async () => {
  try {
    const options = await accountApi.fetchRegistrationOptions();
    majors.value = options.majors;
    entryYears.value = options.entryYears;
  } catch {
    // Registration options are optional; users can still enter values manually.
  }
});

onBeforeUnmount(() => {
  if (timer) clearInterval(timer);
});
</script>

<template>
  <main class="auth-page">
    <section class="auth-card" aria-labelledby="register-heading">
      <div class="auth-brand">
        <el-icon><Calendar /></el-icon>
        <strong>学业规划与选课决策系统</strong>
      </div>
      <div class="auth-head">
        <h1 id="register-heading">注册学生账号</h1>
      </div>

      <el-alert
        v-if="errorMessage"
        :title="errorMessage"
        type="error"
        show-icon
        :closable="false"
        class="auth-alert"
      />
      <el-alert
        v-if="infoMessage"
        :title="infoMessage"
        type="success"
        show-icon
        :closable="false"
        class="auth-alert"
      />

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @submit.prevent="handleSubmit"
      >
        <input
          v-model="form.website"
          type="text"
          name="website"
          tabindex="-1"
          autocomplete="off"
          aria-hidden="true"
          class="hp-field"
        />

        <div class="form-grid">
          <el-form-item label="用户名" prop="username">
            <el-input
              v-model="form.username"
              autocomplete="username"
              placeholder="4–32 位字母/数字/下划线"
              clearable
            />
          </el-form-item>
          <el-form-item label="姓名 / 昵称" prop="displayName">
            <el-input v-model="form.displayName" placeholder="用于页面展示，可随时修改" clearable />
          </el-form-item>
        </div>

        <el-form-item label="邮箱" prop="email">
          <el-input
            v-model="form.email"
            autocomplete="email"
            placeholder="用于接收验证码及找回密码"
            clearable
          />
        </el-form-item>

        <el-form-item label="邮箱验证码" prop="emailCode">
          <div class="inline-row">
            <el-input
              ref="emailCodeInputRef"
              v-model="form.emailCode"
              placeholder="6 位数字验证码"
              maxlength="6"
              autocomplete="one-time-code"
            />
            <el-button
              :disabled="cooldown > 0 || sendingCode"
              :loading="sendingCode"
              @click="openCaptchaDialog"
            >
              {{ cooldown > 0 ? `${cooldown}s 后重试` : '发送验证码' }}
            </el-button>
          </div>
        </el-form-item>

        <div class="form-grid">
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              autocomplete="new-password"
              placeholder="至少 8 位，含字母和数字"
              show-password
            />
          </el-form-item>
          <el-form-item label="确认密码" prop="confirmPassword">
            <el-input
              v-model="form.confirmPassword"
              type="password"
              autocomplete="new-password"
              placeholder="再次输入密码"
              show-password
            />
          </el-form-item>
        </div>

        <div class="form-grid">
          <el-form-item label="专业（选填）">
            <el-select
              v-model="form.major"
              filterable
              allow-create
              default-first-option
              clearable
              placeholder="可选择或输入专业"
              style="width: 100%"
            >
              <el-option v-for="m in majors" :key="m" :label="m" :value="m" />
            </el-select>
          </el-form-item>
          <el-form-item label="入学年份（选填）">
            <el-select
              v-model="form.entryYear"
              clearable
              placeholder="选择入学年份"
              style="width: 100%"
            >
              <el-option v-for="y in entryYears" :key="y" :label="`${y} 级`" :value="y" />
            </el-select>
          </el-form-item>
        </div>

        <el-form-item label="手机号（选填）">
          <el-input v-model="form.phone" placeholder="选填" clearable />
        </el-form-item>

        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="submitting" class="submit-btn">
            注册并登录
          </el-button>
        </el-form-item>
      </el-form>

      <div class="auth-footer">已有账号？<router-link to="/login">返回登录</router-link></div>
    </section>

    <el-dialog
      v-model="captchaDialogVisible"
      title="安全验证"
      width="380px"
      align-center
      :close-on-click-modal="!sendingCode"
      @closed="resetCaptchaDialog"
    >
      <p class="captcha-dialog-tip">请输入图形验证码，验证通过后将自动发送邮箱验证码。</p>
      <el-alert
        v-if="captchaDialogError"
        :title="captchaDialogError"
        type="error"
        show-icon
        :closable="false"
        class="auth-alert"
      />
      <div class="inline-row">
        <el-input
          ref="captchaInputRef"
          v-model="form.captchaCode"
          placeholder="请输入右侧字符"
          maxlength="8"
          autocomplete="off"
          @keyup.enter="confirmCaptchaAndSend"
        />
        <button
          type="button"
          class="captcha-img-btn"
          :disabled="loadingCaptcha || sendingCode"
          title="点击刷新验证码"
          @click="refreshCaptcha"
        >
          <img v-if="captchaImage" :src="captchaImage" alt="图形验证码" />
          <span v-else>加载中…</span>
        </button>
      </div>
      <template #footer>
        <el-button :disabled="sendingCode" @click="resetCaptchaDialog">取消</el-button>
        <el-button type="primary" :loading="sendingCode" @click="confirmCaptchaAndSend">
          确定
        </el-button>
      </template>
    </el-dialog>
  </main>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 36px 16px;
  background: var(--cms-login-bg-left);
}
.auth-card {
  width: min(100%, 540px);
  border: 1px solid var(--cms-login-panel-border);
  border-radius: 12px;
  background: var(--cms-bg-surface);
  padding: clamp(24px, 4vw, 38px);
  box-shadow: 0 10px 30px var(--cms-login-shadow);
}
.auth-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--cms-login-brand);
  margin-bottom: 14px;
}
.auth-brand > .el-icon {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--cms-login-brand);
  color: var(--cms-bg-surface);
  font-size: 18px;
}
.auth-head h1 {
  margin: 0 0 18px;
  font-size: 24px;
  color: var(--cms-heading-color);
}
.captcha-dialog-tip {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--cms-text-secondary);
}
.auth-alert {
  margin-bottom: 14px;
}
.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 14px;
}
.inline-row {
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
.submit-btn {
  width: 100%;
}
.auth-footer {
  text-align: center;
  font-size: 13.5px;
  color: var(--cms-nav-text);
  border-top: 1px solid var(--cms-border-color);
  padding-top: 14px;
}
.auth-footer a {
  color: var(--cms-primary, #0f766e);
  font-weight: 500;
  text-decoration: none;
}
.auth-footer a:hover {
  text-decoration: underline;
}
.hp-field {
  position: absolute;
  left: -9999px;
  width: 1px;
  height: 1px;
  opacity: 0;
}
@media (max-width: 600px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
