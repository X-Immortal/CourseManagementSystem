<script setup lang="ts">
import {
  ElAlert,
  ElButton,
  ElCard,
  ElDescriptions,
  ElDescriptionsItem,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElSwitch,
  ElTabPane,
  ElTable,
  ElTableColumn,
  ElTabs,
  ElTag,
  type FormInstance,
  type FormRules,
  type InputInstance,
} from 'element-plus';
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { createAccountApi } from '../account/api';
import { ROLE_LABELS } from '../config/portals';
import { toApiClientError } from '../http/client';
import type { PortalAuthModule } from '../stores/auth';
import type { AccountProfile } from '../types/auth';
import {
  activityLabels,
  listActivities,
  type Activity,
  type ActivityAction,
} from '../workspace/activities';

const props = defineProps<{
  authModule: PortalAuthModule;
}>();

const route = useRoute();
const router = useRouter();
const authStore = props.authModule.useAuthStore();
const portal = props.authModule.portalDescriptor;
const accountApi = createAccountApi(props.authModule.apiClient, portal.key);

type AccountTab = 'profile' | 'security' | 'activity';

function resolveTab(tab: unknown): AccountTab {
  if (tab === 'security') return 'security';
  if (tab === 'activity' && portal.key === 'student') return 'activity';
  return 'profile';
}

const activeTab = ref<AccountTab>(resolveTab(route.query.tab));
const loading = ref(false);
const savingProfile = ref(false);
const savingPassword = ref(false);
const revoking = ref(false);
const profile = ref<AccountProfile | null>(null);
const loadError = ref<string | null>(null);
const majors = ref<string[]>([]);
const entryYears = ref<number[]>([]);

// 学生端个人操作记录（简洁列表）
const activityEntries = ref<Activity[]>([]);
const activityPage = ref(0);
const activityHasMore = ref(false);
const activityLoading = ref(false);
const activityLoaded = ref(false);
const activityError = ref<string | null>(null);
let activityRequestSeq = 0;

const profileFormRef = ref<FormInstance>();
const profileForm = reactive({
  displayName: '',
  department: '',
  major: '',
  entryYear: undefined as number | undefined,
  phone: '',
  rebindProgram: true,
});

const profileRules: FormRules<typeof profileForm> = {
  displayName: [
    { required: true, message: '请输入姓名或昵称', trigger: 'blur' },
    { max: 50, message: '不能超过 50 个字符', trigger: 'blur' },
  ],
};

// 邮箱换绑
const showEmailForm = ref(false);
const captchaDialogVisible = ref(false);
const captchaDialogError = ref<string | null>(null);
const savingEmail = ref(false);
const sendingEmailCode = ref(false);
const loadingCaptcha = ref(false);
const captchaId = ref('');
const captchaImage = ref('');
const cooldown = ref(0);
const emailInfo = ref<string | null>(null);
const emailError = ref<string | null>(null);
const emailFormRef = ref<FormInstance>();
const emailCodeInputRef = ref<InputInstance>();
const captchaInputRef = ref<InputInstance>();
let cooldownTimer: ReturnType<typeof setInterval> | null = null;

const emailForm = reactive({
  newEmail: '',
  captchaCode: '',
  emailCode: '',
  currentPassword: '',
});

const emailRules: FormRules<typeof emailForm> = {
  newEmail: [
    { required: true, message: '请输入新邮箱地址', trigger: 'blur' },
    { type: 'email', message: '请输入有效的邮箱地址', trigger: 'blur' },
  ],
  emailCode: [
    { required: true, message: '请输入 6 位邮箱验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码应为 6 位数字', trigger: 'blur' },
  ],
  currentPassword: [{ required: true, message: '请输入当前登录密码', trigger: 'blur' }],
};

// 修改密码
const passwordFormRef = ref<FormInstance>();
const passwordForm = reactive({
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
});

const passwordRules: FormRules<typeof passwordForm> = {
  currentPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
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
        if (value !== passwordForm.newPassword) {
          callback(new Error('两次输入的密码不一致'));
          return;
        }
        callback();
      },
      trigger: 'blur',
    },
  ],
};

const forcePasswordNotice = computed(() =>
  Boolean(profile.value?.mustChangePassword || authStore.user?.mustChangePassword),
);

watch(
  () => route.query.tab,
  (tab) => {
    activeTab.value = resolveTab(tab);
  },
);

watch(activeTab, (tab) => {
  if (route.query.tab !== tab) {
    void router.replace({ query: { ...route.query, tab } });
  }
  if (tab === 'activity' && portal.key === 'student' && !activityLoaded.value) {
    void loadActivities();
  }
});

watch(activityPage, () => {
  if (activeTab.value === 'activity' && portal.key === 'student') {
    void loadActivities();
  }
});

async function loadActivities(): Promise<void> {
  const seq = ++activityRequestSeq;
  activityLoading.value = true;
  activityError.value = null;
  try {
    const data = await listActivities(props.authModule.apiClient, {
      termId: null,
      page: activityPage.value,
      search: '',
    });
    if (seq === activityRequestSeq) {
      activityEntries.value = data.entries;
      activityHasMore.value = data.hasMore;
      activityLoaded.value = true;
    }
  } catch (error) {
    if (seq === activityRequestSeq) {
      activityError.value = toApiClientError(error).message;
    }
  } finally {
    if (seq === activityRequestSeq) {
      activityLoading.value = false;
    }
  }
}

function formatTime(iso: string | null | undefined): string {
  if (!iso) return '暂无记录';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString('zh-CN', { hour12: false });
}

function syncProfileForm(data: AccountProfile): void {
  profileForm.displayName = data.displayName;
  profileForm.department = data.department ?? '';
  profileForm.major = data.major ?? '';
  profileForm.entryYear = data.entryYear ?? undefined;
  profileForm.phone = data.phone ?? '';
}

async function loadProfile(): Promise<void> {
  loading.value = true;
  loadError.value = null;
  try {
    const data = await accountApi.fetchProfile();
    profile.value = data;
    syncProfileForm(data);
    if (data.mustChangePassword) {
      activeTab.value = 'security';
    }
  } catch (error) {
    loadError.value = toApiClientError(error).message;
  } finally {
    loading.value = false;
  }
}

async function handleSaveProfile(): Promise<void> {
  if (!profileFormRef.value) return;
  const valid = await profileFormRef.value.validate().catch(() => false);
  if (!valid) return;

  savingProfile.value = true;
  try {
    const updated = await accountApi.updateProfile({
      displayName: profileForm.displayName.trim(),
      department: profileForm.department.trim() || null,
      major: portal.key === 'student' ? profileForm.major.trim() || null : null,
      entryYear: portal.key === 'student' ? (profileForm.entryYear ?? null) : null,
      phone: profileForm.phone.trim() || null,
      rebindProgram: profileForm.rebindProgram,
    });
    profile.value = updated;
    syncProfileForm(updated);
    authStore.updateDisplayName(updated.displayName);
    ElMessage.success('个人资料已保存');
  } catch (error) {
    ElMessage.error(toApiClientError(error).message);
  } finally {
    savingProfile.value = false;
  }
}

async function refreshCaptcha(): Promise<void> {
  loadingCaptcha.value = true;
  try {
    const res = await accountApi.fetchCaptcha();
    captchaId.value = res.captchaId;
    captchaImage.value = res.imageDataUrl;
    emailForm.captchaCode = '';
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
  emailForm.captchaCode = '';
}

function openEmailForm(): void {
  showEmailForm.value = true;
  emailError.value = null;
  emailInfo.value = null;
  emailForm.newEmail = '';
  emailForm.emailCode = '';
  emailForm.currentPassword = '';
  resetCaptchaDialog();
}

function closeEmailForm(): void {
  showEmailForm.value = false;
  resetCaptchaDialog();
}

function startCooldown(seconds: number): void {
  if (cooldownTimer) clearInterval(cooldownTimer);
  cooldown.value = seconds;
  cooldownTimer = setInterval(() => {
    if (cooldown.value <= 1) {
      cooldown.value = 0;
      if (cooldownTimer) {
        clearInterval(cooldownTimer);
        cooldownTimer = null;
      }
    } else {
      cooldown.value -= 1;
    }
  }, 1000);
}

async function openCaptchaDialog(): Promise<void> {
  emailError.value = null;
  emailInfo.value = null;
  if (!emailForm.newEmail.trim()) {
    emailError.value = '请先输入新邮箱地址';
    return;
  }
  const emailValid = await emailFormRef.value
    ?.validateField('newEmail')
    .then(() => true)
    .catch(() => false);
  if (emailValid === false) return;

  captchaDialogError.value = null;
  captchaDialogVisible.value = true;
  await refreshCaptcha();
}

async function confirmCaptchaAndSend(): Promise<void> {
  captchaDialogError.value = null;
  if (!emailForm.captchaCode.trim()) {
    captchaDialogError.value = '请输入图形验证码';
    return;
  }
  sendingEmailCode.value = true;
  try {
    const res = await accountApi.sendEmailCode({
      scene: 'CHANGE_EMAIL',
      email: emailForm.newEmail.trim(),
      captchaId: captchaId.value,
      captchaCode: emailForm.captchaCode.trim(),
    });
    startCooldown(res.cooldownSeconds || 60);
    emailInfo.value = res.devCode
      ? `验证码已发送（开发模式验证码：${res.devCode}）`
      : '验证码已发送至新邮箱，请查收';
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
      emailError.value = message;
    }
  } finally {
    sendingEmailCode.value = false;
  }
}

async function handleChangeEmail(): Promise<void> {
  if (!emailFormRef.value) return;
  const valid = await emailFormRef.value.validate().catch(() => false);
  if (!valid) return;

  savingEmail.value = true;
  emailError.value = null;
  try {
    const updated = await accountApi.changeEmail({
      newEmail: emailForm.newEmail.trim(),
      emailCode: emailForm.emailCode.trim(),
      currentPassword: emailForm.currentPassword,
    });
    profile.value = updated;
    closeEmailForm();
    ElMessage.success('绑定邮箱已更新');
  } catch (error) {
    emailError.value = toApiClientError(error).message;
  } finally {
    savingEmail.value = false;
  }
}

async function handleChangePassword(): Promise<void> {
  if (!passwordFormRef.value) return;
  const valid = await passwordFormRef.value.validate().catch(() => false);
  if (!valid) return;

  savingPassword.value = true;
  try {
    const session = await accountApi.changePassword({
      currentPassword: passwordForm.currentPassword,
      newPassword: passwordForm.newPassword,
    });
    authStore.applySession(session);
    passwordForm.currentPassword = '';
    passwordForm.newPassword = '';
    passwordForm.confirmPassword = '';
    if (profile.value) {
      profile.value = {
        ...profile.value,
        mustChangePassword: false,
        passwordChangedAt: new Date().toISOString(),
      };
    }
    ElMessage.success('密码修改成功，其他设备登录状态已失效');
    if (route.query.force === '1') {
      await router.replace(portal.defaultHomePath);
    }
  } catch (error) {
    ElMessage.error(toApiClientError(error).message);
  } finally {
    savingPassword.value = false;
  }
}

async function handleRevokeOthers(): Promise<void> {
  try {
    await ElMessageBox.confirm('确定要退出除当前浏览器外的所有其他设备会话吗？', '退出其他设备', {
      type: 'warning',
      confirmButtonText: '确认退出',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  revoking.value = true;
  try {
    const session = await accountApi.revokeOtherSessions();
    authStore.applySession(session);
    ElMessage.success('已退出其他设备的登录状态');
  } catch (error) {
    ElMessage.error(toApiClientError(error).message);
  } finally {
    revoking.value = false;
  }
}

onMounted(async () => {
  await loadProfile();
  if (portal.key === 'student') {
    if (activeTab.value === 'activity') {
      void loadActivities();
    }
    try {
      const opts = await accountApi.fetchRegistrationOptions();
      majors.value = opts.majors;
      entryYears.value = opts.entryYears;
    } catch {
      // Optional dropdown suggestions.
    }
  }
});

onBeforeUnmount(() => {
  if (cooldownTimer) clearInterval(cooldownTimer);
});
</script>

<template>
  <section class="account-page">
    <header class="page-head">
      <div>
        <h1>个人中心</h1>
        <p>
          {{
            portal.key === 'student'
              ? '管理个人账号资料、绑定邮箱、登录密码与操作记录。'
              : '管理个人账号资料、绑定邮箱与登录密码安全设置。'
          }}
        </p>
      </div>
    </header>

    <el-alert
      v-if="forcePasswordNotice"
      title="当前账号使用的是初始或重置后的临时密码，请先完成密码修改后再继续使用。"
      type="warning"
      show-icon
      :closable="false"
      class="page-alert"
    />

    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      show-icon
      :closable="false"
      class="page-alert"
    />

    <el-card v-loading="loading" shadow="never" class="account-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="基本资料" name="profile">
          <div v-if="profile" class="tab-grid">
            <el-descriptions :column="2" border class="summary-desc">
              <el-descriptions-item label="登录账号">
                <code>{{ profile.username }}</code>
              </el-descriptions-item>
              <el-descriptions-item label="账号角色">
                <el-tag size="small">{{ ROLE_LABELS[profile.role] }}</el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="账号状态">
                <el-tag :type="profile.status === 'ACTIVE' ? 'success' : 'danger'" size="small">
                  {{ profile.status === 'ACTIVE' ? '正常' : '已停用' }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="绑定邮箱">
                <span>{{ profile.email || '未绑定' }}</span>
                <el-button link type="primary" class="inline-btn" @click="openEmailForm">
                  {{ profile.email ? '更换邮箱' : '绑定邮箱' }}
                </el-button>
              </el-descriptions-item>
              <el-descriptions-item v-if="portal.key === 'student'" label="当前培养方案" :span="2">
                <span v-if="profile.boundProgram">
                  {{ profile.boundProgram.name }}（{{ profile.boundProgram.code }}）
                </span>
                <span v-else class="muted">暂未匹配培养方案，可填写专业与入学年份自动匹配</span>
              </el-descriptions-item>
            </el-descriptions>

            <div v-if="showEmailForm" class="sub-panel">
              <h3>{{ profile.email ? '更换绑定邮箱' : '绑定邮箱' }}</h3>
              <el-alert
                v-if="emailError"
                :title="emailError"
                type="error"
                show-icon
                :closable="false"
                class="page-alert"
              />
              <el-alert
                v-if="emailInfo"
                :title="emailInfo"
                type="success"
                show-icon
                :closable="false"
                class="page-alert"
              />
              <el-form
                ref="emailFormRef"
                :model="emailForm"
                :rules="emailRules"
                label-position="top"
                class="narrow-form"
                @submit.prevent="handleChangeEmail"
              >
                <el-form-item label="新邮箱地址" prop="newEmail">
                  <el-input v-model="emailForm.newEmail" placeholder="请输入新邮箱" clearable />
                </el-form-item>
                <el-form-item label="新邮箱验证码" prop="emailCode">
                  <div class="inline-row">
                    <el-input
                      ref="emailCodeInputRef"
                      v-model="emailForm.emailCode"
                      placeholder="6 位数字验证码"
                      maxlength="6"
                    />
                    <el-button
                      :disabled="cooldown > 0 || sendingEmailCode"
                      :loading="sendingEmailCode"
                      @click="openCaptchaDialog"
                    >
                      {{ cooldown > 0 ? `${cooldown}s 后重试` : '发送验证码' }}
                    </el-button>
                  </div>
                </el-form-item>
                <el-form-item label="当前登录密码" prop="currentPassword">
                  <el-input
                    v-model="emailForm.currentPassword"
                    type="password"
                    show-password
                    placeholder="请输入当前登录密码以确认身份"
                  />
                </el-form-item>
                <div class="btn-row">
                  <el-button type="primary" native-type="submit" :loading="savingEmail">
                    确认更新邮箱
                  </el-button>
                  <el-button @click="closeEmailForm">取消</el-button>
                </div>
              </el-form>
            </div>

            <el-form
              ref="profileFormRef"
              :model="profileForm"
              :rules="profileRules"
              label-position="top"
              class="narrow-form"
              @submit.prevent="handleSaveProfile"
            >
              <el-form-item label="姓名 / 昵称" prop="displayName">
                <el-input v-model="profileForm.displayName" maxlength="50" clearable />
              </el-form-item>
              <el-form-item label="院系 / 单位">
                <el-input
                  v-model="profileForm.department"
                  maxlength="100"
                  placeholder="选填"
                  clearable
                />
              </el-form-item>
              <template v-if="portal.key === 'student'">
                <div class="two-col">
                  <el-form-item label="专业（用于培养方案与选课参考）">
                    <el-select
                      v-model="profileForm.major"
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
                  <el-form-item label="入学年份">
                    <el-select
                      v-model="profileForm.entryYear"
                      clearable
                      placeholder="选择入学年份"
                      style="width: 100%"
                    >
                      <el-option v-for="y in entryYears" :key="y" :label="`${y} 级`" :value="y" />
                    </el-select>
                  </el-form-item>
                </div>
                <el-form-item label="保存专业/年级时自动匹配对应培养方案">
                  <el-switch v-model="profileForm.rebindProgram" />
                </el-form-item>
              </template>
              <el-form-item label="手机号">
                <el-input v-model="profileForm.phone" maxlength="20" placeholder="选填" clearable />
              </el-form-item>
              <el-form-item>
                <el-button type="primary" native-type="submit" :loading="savingProfile">
                  保存资料
                </el-button>
              </el-form-item>
            </el-form>
          </div>
        </el-tab-pane>

        <el-tab-pane label="安全与密码" name="security">
          <div v-if="profile" class="tab-grid">
            <el-descriptions :column="2" border class="summary-desc">
              <el-descriptions-item label="最近登录时间">
                {{ formatTime(profile.lastLoginAt) }}
              </el-descriptions-item>
              <el-descriptions-item label="上次修改密码">
                {{ formatTime(profile.passwordChangedAt) }}
              </el-descriptions-item>
              <el-descriptions-item label="账号创建时间">
                {{ formatTime(profile.createdAt) }}
              </el-descriptions-item>
              <el-descriptions-item label="多端会话管理">
                <el-button size="small" plain :loading="revoking" @click="handleRevokeOthers">
                  退出其他设备
                </el-button>
              </el-descriptions-item>
            </el-descriptions>

            <el-form
              ref="passwordFormRef"
              :model="passwordForm"
              :rules="passwordRules"
              label-position="top"
              class="narrow-form"
              @submit.prevent="handleChangePassword"
            >
              <h3>修改登录密码</h3>
              <el-form-item label="当前密码" prop="currentPassword">
                <el-input
                  v-model="passwordForm.currentPassword"
                  type="password"
                  autocomplete="current-password"
                  show-password
                />
              </el-form-item>
              <el-form-item label="新密码" prop="newPassword">
                <el-input
                  v-model="passwordForm.newPassword"
                  type="password"
                  autocomplete="new-password"
                  placeholder="至少 8 位，需同时包含字母和数字"
                  show-password
                />
              </el-form-item>
              <el-form-item label="确认新密码" prop="confirmPassword">
                <el-input
                  v-model="passwordForm.confirmPassword"
                  type="password"
                  autocomplete="new-password"
                  show-password
                />
              </el-form-item>
              <el-form-item>
                <el-button type="primary" native-type="submit" :loading="savingPassword">
                  确认修改密码
                </el-button>
              </el-form-item>
            </el-form>
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="portal.key === 'student'" label="操作记录" name="activity">
          <div class="activity-panel">
            <el-alert
              v-if="activityError"
              :title="activityError"
              type="error"
              show-icon
              :closable="false"
              class="page-alert"
            >
              <template #default>
                <el-button size="small" @click="loadActivities">重试</el-button>
              </template>
            </el-alert>
            <el-table
              v-else
              v-loading="activityLoading"
              :data="activityEntries"
              empty-text="暂无操作记录"
              row-key="id"
            >
              <el-table-column label="操作时间" min-width="166">
                <template #default="{ row }">{{ formatTime(row.occurredAt) }}</template>
              </el-table-column>
              <el-table-column label="操作" min-width="136">
                <template #default="{ row }">{{
                  activityLabels[row.action as ActivityAction] ?? row.action
                }}</template>
              </el-table-column>
              <el-table-column label="课程及班号" min-width="180">
                <template #default="{ row }">{{
                  [row.courseCode, row.courseName, row.classCode].filter(Boolean).join(' · ') || '—'
                }}</template>
              </el-table-column>
              <el-table-column label="说明" min-width="220">
                <template #default="{ row }">{{ row.detail || '—' }}</template>
              </el-table-column>
            </el-table>
            <div v-if="activityPage > 0 || activityHasMore" class="activity-pager">
              <el-button
                size="small"
                :disabled="activityPage === 0 || activityLoading"
                @click="activityPage--"
              >
                上一页
              </el-button>
              <span class="cms-tabular">第 {{ activityPage + 1 }} 页</span>
              <el-button
                size="small"
                :disabled="!activityHasMore || activityLoading"
                @click="activityPage++"
              >
                下一页
              </el-button>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog
      v-model="captchaDialogVisible"
      title="安全验证"
      width="380px"
      align-center
      :close-on-click-modal="!sendingEmailCode"
      @closed="resetCaptchaDialog"
    >
      <p class="captcha-dialog-tip">请输入图形验证码，验证通过后将自动发送邮箱验证码。</p>
      <el-alert
        v-if="captchaDialogError"
        :title="captchaDialogError"
        type="error"
        show-icon
        :closable="false"
        class="page-alert"
      />
      <div class="inline-row">
        <el-input
          ref="captchaInputRef"
          v-model="emailForm.captchaCode"
          placeholder="请输入右侧字符"
          maxlength="8"
          @keyup.enter="confirmCaptchaAndSend"
        />
        <button
          type="button"
          class="captcha-img-btn"
          :disabled="loadingCaptcha || sendingEmailCode"
          title="点击刷新验证码"
          @click="refreshCaptcha"
        >
          <img v-if="captchaImage" :src="captchaImage" alt="图形验证码" />
          <span v-else>加载中…</span>
        </button>
      </div>
      <template #footer>
        <el-button :disabled="sendingEmailCode" @click="resetCaptchaDialog">取消</el-button>
        <el-button type="primary" :loading="sendingEmailCode" @click="confirmCaptchaAndSend">
          确定
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.account-page {
  display: grid;
  gap: 14px;
}
.page-head h1 {
  margin: 0 0 4px;
  font-size: 22px;
  color: var(--cms-heading-color);
}
.page-head p {
  margin: 0;
  font-size: 13.5px;
  color: var(--cms-muted);
}
.page-alert {
  margin-bottom: 4px;
}
.account-card {
  border-radius: 10px;
}
.tab-grid {
  display: grid;
  gap: 18px;
  padding-top: 6px;
}
.summary-desc {
  max-width: 820px;
}
.narrow-form {
  max-width: 540px;
}
.narrow-form h3,
.sub-panel h3 {
  margin: 0 0 12px;
  font-size: 16px;
  color: var(--cms-heading-color);
}
.sub-panel {
  max-width: 600px;
  padding: 16px;
  border-radius: 8px;
  border: 1px solid var(--cms-border-color);
  background: var(--cms-bg-subtle, #f8fafc);
}
.two-col {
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
.captcha-dialog-tip {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--cms-text-secondary);
}

.captcha-img-btn {
  flex-shrink: 0;
  padding: 0;
  width: 120px;
  height: 40px;
  border: 1px solid var(--cms-border-color);
  border-radius: 6px;
  background: #ffffff;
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
.inline-btn {
  margin-left: 10px;
}
.btn-row {
  display: flex;
  gap: 10px;
}
.muted {
  color: var(--cms-muted);
  font-size: 13px;
}
.activity-panel {
  display: grid;
  gap: 12px;
  padding-top: 4px;
}
.activity-pager {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--cms-text-secondary);
}
@media (max-width: 640px) {
  .two-col {
    grid-template-columns: 1fr;
  }
}
</style>
