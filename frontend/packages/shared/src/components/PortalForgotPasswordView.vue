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
import { Calendar } from '@element-plus/icons-vue';
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { createAccountApi } from '../account/api';
import { toApiClientError } from '../http/client';
import type { PortalAuthModule } from '../stores/auth';

const props = defineProps<{
  authModule: PortalAuthModule;
}>();

const router = useRouter();
const portal = props.authModule.portalDescriptor;
const accountApi = createAccountApi(props.authModule.apiClient, portal.key);

const formRef = ref<FormInstance>();
const submitting = ref(false);
const sendingCode = ref(false);
const loadingCaptcha = ref(false);
const errorMessage = ref<string | null>(null);
const infoMessage = ref<string | null>(null);
const completed = ref(false);
const captchaId = ref('');
const captchaImage = ref('');
const cooldown = ref(0);
let timer: ReturnType<typeof setInterval> | null = null;

const form = reactive({
  email: '',
  captchaCode: '',
  emailCode: '',
  newPassword: '',
  confirmPassword: '',
});

const rules: FormRules<typeof form> = {
  email: [
    { required: true, message: '请输入绑定邮箱', trigger: 'blur' },
    { type: 'email', message: '请输入有效的邮箱地址', trigger: 'blur' },
  ],
  emailCode: [
    { required: true, message: '请输入 6 位邮箱验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码应为 6 位数字', trigger: 'blur' },
  ],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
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
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.newPassword) {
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
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loadingCaptcha.value = false;
  }
}

async function handleSendEmailCode(): Promise<void> {
  errorMessage.value = null;
  infoMessage.value = null;
  if (!form.email.trim()) {
    errorMessage.value = '请先输入绑定邮箱';
    return;
  }
  if (!form.captchaCode.trim()) {
    errorMessage.value = '请先输入图形验证码';
    return;
  }
  sendingCode.value = true;
  try {
    const res = await accountApi.sendEmailCode({
      scene: 'RESET_PASSWORD',
      email: form.email.trim(),
      portal: portal.key,
      captchaId: captchaId.value,
      captchaCode: form.captchaCode.trim(),
    });
    startCooldown(res.cooldownSeconds || 60);
    infoMessage.value = res.devCode
      ? `若该邮箱已注册，验证码已发送（开发模式验证码：${res.devCode}）`
      : '若该邮箱已注册，6 位验证码已发送至邮箱，请查收';
    await refreshCaptcha();
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
    await refreshCaptcha();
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
    await accountApi.resetPassword({
      email: form.email.trim(),
      emailCode: form.emailCode.trim(),
      newPassword: form.newPassword,
    });
    completed.value = true;
    infoMessage.value = '密码已重置，所有旧设备登录状态已失效，请使用新密码重新登录。';
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    submitting.value = false;
  }
}

onMounted(() => {
  void refreshCaptcha();
});

onBeforeUnmount(() => {
  if (timer) clearInterval(timer);
});
</script>

<template>
  <main class="auth-page">
    <section class="auth-card" aria-labelledby="forgot-heading">
      <div class="auth-brand">
        <el-icon><Calendar /></el-icon>
        <strong>学业规划与选课决策系统 · {{ portal.shortLabel }}</strong>
      </div>
      <div class="auth-head">
        <h1 id="forgot-heading">找回密码</h1>
        <p>通过账号绑定邮箱获取验证码并设置新密码。如未绑定邮箱，请联系系统管理员重置。</p>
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

      <div v-if="completed" class="done-box">
        <el-button type="primary" class="submit-btn" @click="router.replace('/login')">
          前往登录
        </el-button>
      </div>

      <el-form
        v-else
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @submit.prevent="handleSubmit"
      >
        <el-form-item label="绑定邮箱" prop="email">
          <el-input
            v-model="form.email"
            autocomplete="email"
            placeholder="请输入绑定邮箱"
            clearable
          />
        </el-form-item>

        <el-form-item label="图形验证码">
          <div class="inline-row">
            <el-input
              v-model="form.captchaCode"
              placeholder="请输入右侧字符"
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

        <el-form-item label="邮箱验证码" prop="emailCode">
          <div class="inline-row">
            <el-input
              v-model="form.emailCode"
              placeholder="6 位数字验证码"
              maxlength="6"
              autocomplete="one-time-code"
            />
            <el-button
              :disabled="cooldown > 0 || sendingCode"
              :loading="sendingCode"
              @click="handleSendEmailCode"
            >
              {{ cooldown > 0 ? `${cooldown}s 后重试` : '发送验证码' }}
            </el-button>
          </div>
        </el-form-item>

        <el-form-item label="新密码" prop="newPassword">
          <el-input
            v-model="form.newPassword"
            type="password"
            autocomplete="new-password"
            placeholder="至少 8 位，含字母和数字"
            show-password
          />
        </el-form-item>

        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            autocomplete="new-password"
            placeholder="再次输入新密码"
            show-password
          />
        </el-form-item>

        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="submitting" class="submit-btn">
            重置密码
          </el-button>
        </el-form-item>
      </el-form>

      <div class="auth-footer">
        <router-link to="/login">返回登录</router-link>
      </div>
    </section>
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
  width: min(100%, 460px);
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
  margin: 0 0 6px;
  font-size: 24px;
  color: var(--cms-heading-color);
}
.auth-head p {
  margin: 0 0 18px;
  font-size: 13.5px;
  color: var(--cms-login-muted);
}
.auth-alert {
  margin-bottom: 14px;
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
.done-box {
  margin: 18px 0;
}
.auth-footer {
  text-align: center;
  font-size: 13.5px;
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
</style>
