<script setup lang="ts">
import {
  ElAlert,
  ElButton,
  ElCard,
  ElDialog,
  ElDrawer,
  ElForm,
  ElFormItem,
  ElInput,
  ElInputNumber,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElPagination,
  ElSelect,
  ElSwitch,
  ElTable,
  ElTableColumn,
  ElTag,
  type FormInstance,
  type FormRules,
} from 'element-plus';
import { onMounted, reactive, ref } from 'vue';
import {
  createAccountApi,
  toApiClientError,
  usePortal,
  type AccountProfile,
  type AccountStatus,
  type UserRole,
} from '@cms/shared';

const { api } = usePortal();
const accountApi = createAccountApi(api, 'admin');

const ROLE_TEXT: Record<UserRole, string> = {
  STUDENT: '学生',
  TEACHER: '任课教师',
  ADMIN: '系统管理员',
};

const loading = ref(false);
const errorMessage = ref('');
const items = ref<AccountProfile[]>([]);
const total = ref(0);
const page = ref(1);
const pageSize = ref(20);

const filters = reactive({
  role: '',
  status: '',
  keyword: '',
});

const drawerOpen = ref(false);
const drawerMode = ref<'create' | 'edit'>('create');
const editingId = ref<number | null>(null);
const editingRole = ref<UserRole>('STUDENT');
const submitting = ref(false);
const formRef = ref<FormInstance>();

const form = reactive({
  username: '',
  displayName: '',
  role: 'STUDENT' as UserRole,
  password: '',
  department: '',
  major: '',
  entryYear: undefined as number | undefined,
  email: '',
  phone: '',
  mustChangePassword: true,
  rebindProgram: true,
});

const formRules: FormRules<typeof form> = {
  username: [
    {
      validator: (_rule, value, callback) => {
        if (drawerMode.value === 'create' && !/^[a-zA-Z0-9_-]{4,32}$/.test(String(value || ''))) {
          callback(new Error('需为 4–32 位字母、数字、下划线或短横线'));
          return;
        }
        callback();
      },
      trigger: 'blur',
    },
  ],
  displayName: [
    { required: true, message: '请输入姓名或昵称', trigger: 'blur' },
    { max: 50, message: '不能超过 50 个字符', trigger: 'blur' },
  ],
};

const passwordDialogOpen = ref(false);
const passwordDialogTitle = ref('');
const passwordDialogUsername = ref('');
const temporaryPassword = ref('');

function formatTime(iso: string | null | undefined): string {
  if (!iso) return '—';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString('zh-CN', { hour12: false });
}

async function loadAccounts(targetPage = page.value): Promise<void> {
  loading.value = true;
  errorMessage.value = '';
  page.value = targetPage;
  try {
    const res = await accountApi.adminListAccounts({
      role: filters.role || undefined,
      status: filters.status || undefined,
      keyword: filters.keyword.trim() || undefined,
      page: page.value,
      size: pageSize.value,
    });
    const visible = res.items.filter((item) => item.role !== 'TEACHER');
    items.value = visible;
    total.value = filters.role
      ? res.total
      : Math.max(visible.length, res.total - (res.items.length - visible.length));
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loading.value = false;
  }
}

function resetFilters(): void {
  filters.role = '';
  filters.status = '';
  filters.keyword = '';
  void loadAccounts(1);
}

function openCreateDrawer(): void {
  drawerMode.value = 'create';
  editingId.value = null;
  form.username = '';
  form.displayName = '';
  form.role = 'STUDENT';
  form.password = '';
  form.department = '';
  form.major = '';
  form.entryYear = undefined;
  form.email = '';
  form.phone = '';
  form.mustChangePassword = true;
  form.rebindProgram = true;
  drawerOpen.value = true;
}

function openEditDrawer(row: AccountProfile): void {
  drawerMode.value = 'edit';
  editingId.value = row.id;
  editingRole.value = row.role;
  form.username = row.username;
  form.displayName = row.displayName;
  form.role = row.role;
  form.password = '';
  form.department = row.department ?? '';
  form.major = row.major ?? '';
  form.entryYear = row.entryYear ?? undefined;
  form.email = row.email ?? '';
  form.phone = row.phone ?? '';
  form.rebindProgram = false;
  drawerOpen.value = true;
}

async function handleSave(): Promise<void> {
  if (!formRef.value) return;
  const valid = await formRef.value.validate().catch(() => false);
  if (!valid) return;

  submitting.value = true;
  try {
    if (drawerMode.value === 'create') {
      const res = await accountApi.adminCreateAccount({
        username: form.username.trim(),
        displayName: form.displayName.trim(),
        role: form.role,
        password: form.password.trim() || undefined,
        department: form.department.trim() || null,
        major: form.role === 'STUDENT' ? form.major.trim() || null : null,
        entryYear: form.role === 'STUDENT' ? (form.entryYear ?? null) : null,
        email: form.email.trim() || null,
        phone: form.phone.trim() || null,
        mustChangePassword: form.mustChangePassword,
      });
      drawerOpen.value = false;
      passwordDialogTitle.value = '账号创建成功';
      passwordDialogUsername.value = res.account.username;
      temporaryPassword.value = res.temporaryPassword;
      passwordDialogOpen.value = true;
      await loadAccounts(1);
    } else if (editingId.value != null) {
      await accountApi.adminUpdateAccount(editingId.value, {
        displayName: form.displayName.trim(),
        department: form.department.trim() || null,
        major: editingRole.value === 'STUDENT' ? form.major.trim() || null : null,
        entryYear: editingRole.value === 'STUDENT' ? (form.entryYear ?? null) : null,
        email: form.email.trim() || null,
        phone: form.phone.trim() || null,
        rebindProgram: form.rebindProgram,
      });
      drawerOpen.value = false;
      ElMessage.success('账号信息已更新');
      await loadAccounts();
    }
  } catch (error) {
    ElMessage.error(toApiClientError(error).message);
  } finally {
    submitting.value = false;
  }
}

async function handleToggleStatus(row: AccountProfile): Promise<void> {
  const nextStatus: AccountStatus = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE';
  const actionLabel = nextStatus === 'DISABLED' ? '停用' : '启用';
  try {
    await ElMessageBox.confirm(
      `确定要${actionLabel}账号「${row.displayName}（${row.username}）」吗？${
        nextStatus === 'DISABLED' ? '停用后对方已有登录会话将立即失效。' : ''
      }`,
      `${actionLabel}账号`,
      { type: 'warning', confirmButtonText: `确认${actionLabel}`, cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  try {
    await accountApi.adminToggleStatus(row.id, nextStatus);
    ElMessage.success(`已${actionLabel}账号`);
    await loadAccounts();
  } catch (error) {
    ElMessage.error(toApiClientError(error).message);
  }
}

async function handleResetPassword(row: AccountProfile): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确定要为账号「${row.displayName}（${row.username}）」重置密码吗？系统将生成一次性临时密码并要求其下次登录时修改。`,
      '重置密码',
      { type: 'warning', confirmButtonText: '确认重置', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  try {
    const res = await accountApi.adminResetPassword(row.id);
    passwordDialogTitle.value = '密码已重置';
    passwordDialogUsername.value = res.account.username;
    temporaryPassword.value = res.temporaryPassword;
    passwordDialogOpen.value = true;
    await loadAccounts();
  } catch (error) {
    ElMessage.error(toApiClientError(error).message);
  }
}

async function copyPassword(): Promise<void> {
  try {
    await navigator.clipboard.writeText(temporaryPassword.value);
    ElMessage.success('已复制临时密码');
  } catch {
    ElMessage.info('请手动选中并复制临时密码');
  }
}

onMounted(() => {
  void loadAccounts(1);
});
</script>

<template>
  <section class="accounts-page">
    <header class="page-head">
      <div>
        <h1>账号管理</h1>
        <p>创建与维护学生及系统管理员账号，支持账号启停与临时密码重置。</p>
      </div>
      <el-button type="primary" @click="openCreateDrawer">新建账号</el-button>
    </header>

    <el-alert v-if="errorMessage" :title="errorMessage" type="error" show-icon :closable="false" />

    <el-card shadow="never">
      <div class="toolbar">
        <el-select v-model="filters.role" clearable placeholder="全部角色" style="width: 130px">
          <el-option label="学生" value="STUDENT" />
          <el-option label="系统管理员" value="ADMIN" />
        </el-select>
        <el-select v-model="filters.status" clearable placeholder="全部状态" style="width: 120px">
          <el-option label="正常" value="ACTIVE" />
          <el-option label="已停用" value="DISABLED" />
        </el-select>
        <el-input
          v-model="filters.keyword"
          placeholder="搜索用户名、姓名、邮箱、院系或专业"
          clearable
          style="width: 280px"
          @keyup.enter="loadAccounts(1)"
        />
        <el-button type="primary" plain @click="loadAccounts(1)">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>

      <el-table v-loading="loading" :data="items" stripe border style="width: 100%">
        <el-table-column prop="username" label="用户名" min-width="130" />
        <el-table-column prop="displayName" label="姓名 / 昵称" min-width="120" />
        <el-table-column label="角色" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.role === 'ADMIN' ? 'warning' : 'info'">
              {{ ROLE_TEXT[row.role as UserRole] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="专业 / 院系" min-width="160">
          <template #default="{ row }">
            <span v-if="row.role === 'STUDENT'">
              {{ row.major || '—' }}<span v-if="row.entryYear"> · {{ row.entryYear }}级</span>
            </span>
            <span v-else>{{ row.department || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="email" label="邮箱" min-width="180">
          <template #default="{ row }">{{ row.email || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'" size="small">
              {{ row.status === 'ACTIVE' ? '正常' : '已停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="170">
          <template #default="{ row }">{{ formatTime(row.lastLoginAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              size="small"
              @click="openEditDrawer(row as AccountProfile)"
              >编辑</el-button
            >
            <el-button
              link
              type="warning"
              size="small"
              @click="handleResetPassword(row as AccountProfile)"
            >
              重置密码
            </el-button>
            <el-button
              link
              :type="row.status === 'ACTIVE' ? 'danger' : 'success'"
              size="small"
              @click="handleToggleStatus(row as AccountProfile)"
            >
              {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          :page-size="pageSize"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="loadAccounts"
        />
      </div>
    </el-card>

    <el-drawer
      v-model="drawerOpen"
      :title="drawerMode === 'create' ? '新建账号' : '编辑账号'"
      size="440px"
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="formRules"
        label-position="top"
        @submit.prevent="handleSave"
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            :disabled="drawerMode === 'edit'"
            placeholder="4–32 位字母、数字、下划线或短横线"
          />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" :disabled="drawerMode === 'edit'" style="width: 100%">
            <el-option label="学生" value="STUDENT" />
            <el-option label="系统管理员" value="ADMIN" />
          </el-select>
        </el-form-item>
        <el-form-item label="姓名 / 昵称" prop="displayName">
          <el-input v-model="form.displayName" maxlength="50" />
        </el-form-item>
        <el-form-item v-if="drawerMode === 'create'" label="初始密码（留空则自动生成强密码）">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="留空自动生成 12 位随机密码"
          />
        </el-form-item>
        <el-form-item v-if="drawerMode === 'create'" label="要求首次登录修改密码">
          <el-switch v-model="form.mustChangePassword" />
        </el-form-item>
        <el-form-item label="所属院系 / 单位">
          <el-input v-model="form.department" maxlength="100" clearable />
        </el-form-item>
        <template v-if="form.role === 'STUDENT'">
          <el-form-item label="专业">
            <el-input v-model="form.major" maxlength="100" clearable />
          </el-form-item>
          <el-form-item label="入学年份">
            <el-input-number
              v-model="form.entryYear"
              :min="1990"
              :max="2100"
              :controls="false"
              placeholder="例如 2024"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item v-if="drawerMode === 'edit'" label="保存后自动按专业/年级重新绑定培养方案">
            <el-switch v-model="form.rebindProgram" />
          </el-form-item>
        </template>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" maxlength="120" clearable />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" maxlength="20" clearable />
        </el-form-item>
        <div class="drawer-actions">
          <el-button type="primary" native-type="submit" :loading="submitting">保存</el-button>
          <el-button @click="drawerOpen = false">取消</el-button>
        </div>
      </el-form>
    </el-drawer>

    <el-dialog v-model="passwordDialogOpen" :title="passwordDialogTitle" width="420px">
      <p class="pwd-tip">
        账号
        <strong>{{ passwordDialogUsername }}</strong>
        的一次性密码如下，请及时复制并安全告知用户。关闭弹窗后将无法再次查看明文。
      </p>
      <div class="pwd-box">
        <code>{{ temporaryPassword }}</code>
        <el-button type="primary" plain size="small" @click="copyPassword">复制</el-button>
      </div>
      <template #footer>
        <el-button type="primary" @click="passwordDialogOpen = false">我已记录</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.accounts-page {
  display: grid;
  gap: 14px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 12px;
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
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}
.drawer-actions {
  display: flex;
  gap: 10px;
  margin-top: 12px;
}
.pwd-tip {
  margin: 0 0 12px;
  font-size: 13.5px;
  color: var(--cms-nav-text);
  line-height: 1.6;
}
.pwd-box {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #f1f5f9;
  border: 1px solid var(--cms-border-color);
}
.pwd-box code {
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 0.04em;
}
</style>
