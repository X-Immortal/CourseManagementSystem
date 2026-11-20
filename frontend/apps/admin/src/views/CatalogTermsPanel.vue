<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import type { AxiosInstance } from 'axios';
import { ElMessage } from 'element-plus';
import { toApiClientError } from '@cms/shared';

export interface AdminTermItem {
  id: number;
  name: string;
  weekCount: number;
  startsOn: string;
  enrollmentOpens: string;
  enrollmentCloses: string;
  roundStatus: 'UPCOMING' | 'OPEN' | 'CLOSED';
  sectionCount: number;
  publishedCount: number;
}

const props = defineProps<{
  apiClient: AxiosInstance;
}>();

const emit = defineEmits<{
  changed: [];
}>();

const loading = ref(false);
const saving = ref(false);
const errorMessage = ref<string | null>(null);
const terms = ref<AdminTermItem[]>([]);

const dialogVisible = ref(false);
const editingId = ref<number | null>(null);
const formError = ref<string | null>(null);
const form = reactive({
  name: '',
  weekCount: 18,
  startsOn: '',
  enrollmentOpens: '',
  enrollmentCloses: '',
});

async function loadTerms(): Promise<void> {
  loading.value = true;
  errorMessage.value = null;
  try {
    const { data } = await props.apiClient.get<AdminTermItem[]>('/admin/terms');
    terms.value = data;
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loading.value = false;
  }
}

function openCreate(): void {
  editingId.value = null;
  formError.value = null;
  form.name = '';
  form.weekCount = 18;
  form.startsOn = '';
  form.enrollmentOpens = '';
  form.enrollmentCloses = '';
  dialogVisible.value = true;
}

function openEdit(row: AdminTermItem): void {
  editingId.value = row.id;
  formError.value = null;
  form.name = row.name;
  form.weekCount = row.weekCount;
  form.startsOn = row.startsOn;
  form.enrollmentOpens = row.enrollmentOpens;
  form.enrollmentCloses = row.enrollmentCloses;
  dialogVisible.value = true;
}

async function handleSave(): Promise<void> {
  if (saving.value) return;
  if (!form.name.trim() || !form.startsOn || !form.enrollmentOpens || !form.enrollmentCloses) {
    formError.value = '请完整填写学期名称、开学日期及选课起止时间';
    return;
  }
  saving.value = true;
  formError.value = null;
  try {
    const payload = {
      name: form.name.trim(),
      weekCount: form.weekCount,
      startsOn: form.startsOn,
      enrollmentOpens: new Date(form.enrollmentOpens).toISOString(),
      enrollmentCloses: new Date(form.enrollmentCloses).toISOString(),
    };
    if (editingId.value === null) {
      await props.apiClient.post('/admin/terms', payload);
      ElMessage.success('学期及选课轮次已创建');
    } else {
      await props.apiClient.put(`/admin/terms/${editingId.value}`, payload);
      ElMessage.success('学期与选课窗口已更新（已加行锁校验）');
    }
    dialogVisible.value = false;
    await loadTerms();
    emit('changed');
  } catch (error) {
    formError.value = toApiClientError(error).message;
  } finally {
    saving.value = false;
  }
}

function roundStatusLabel(status: AdminTermItem['roundStatus']): string {
  switch (status) {
    case 'UPCOMING':
      return '未开始';
    case 'OPEN':
      return '开放中';
    case 'CLOSED':
      return '已结束';
  }
}

function roundStatusType(status: AdminTermItem['roundStatus']): 'info' | 'success' | 'warning' {
  switch (status) {
    case 'UPCOMING':
      return 'info';
    case 'OPEN':
      return 'success';
    case 'CLOSED':
      return 'warning';
  }
}

function formatDateTime(value: string): string {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false });
}

onMounted(() => {
  void loadTerms();
});

defineExpose({ reload: loadTerms });
</script>

<template>
  <div class="terms-panel">
    <div class="toolbar">
      <div class="hint-text">
        修改学期选退窗口和教学周数时，服务端先锁定对应学期记录（<code>FOR UPDATE</code
        >），确保与并发选退和发布校验一致。
      </div>
      <div class="toolbar-actions">
        <el-button :loading="loading" @click="loadTerms">刷新</el-button>
        <el-button type="primary" @click="openCreate">新建学期轮次</el-button>
      </div>
    </div>

    <el-alert v-if="errorMessage" type="error" show-icon :closable="false" :title="errorMessage" />

    <el-table v-loading="loading" :data="terms" border stripe size="small">
      <el-table-column prop="name" label="学期名称" min-width="180" />
      <el-table-column prop="weekCount" label="教学周数" width="90" align="center">
        <template #default="{ row }">
          <span class="cms-tabular">{{ row.weekCount }} 周</span>
        </template>
      </el-table-column>
      <el-table-column prop="startsOn" label="开学日期" width="120">
        <template #default="{ row }">
          <span class="cms-tabular">{{ row.startsOn }}</span>
        </template>
      </el-table-column>
      <el-table-column label="补选先到先得窗口" min-width="290">
        <template #default="{ row }">
          <span class="cms-tabular">
            {{ formatDateTime(row.enrollmentOpens) }} ~ {{ formatDateTime(row.enrollmentCloses) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="轮次状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="roundStatusType(row.roundStatus)" size="small">
            {{ roundStatusLabel(row.roundStatus) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="已发布 / 总班数" width="130" align="center">
        <template #default="{ row }">
          <span class="cms-tabular">{{ row.publishedCount }} / {{ row.sectionCount }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="90" align="center">
        <template #default="{ row }">
          <el-button type="primary" link size="small" @click="openEdit(row)">配置</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId === null ? '新建学期与选课轮次' : '配置学期与选课轮次'"
      width="560px"
      destroy-on-close
    >
      <el-alert
        v-if="formError"
        type="error"
        show-icon
        :closable="false"
        :title="formError"
        class="dialog-alert"
      />

      <el-form label-width="112px">
        <el-form-item label="学期名称" required>
          <el-input v-model="form.name" placeholder="例如：2026—2027 春季学期" />
        </el-form-item>
        <el-form-item label="教学周数" required>
          <el-input-number v-model="form.weekCount" :min="1" :max="32" />
        </el-form-item>
        <el-form-item label="开学日期" required>
          <el-date-picker
            v-model="form.startsOn"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择开学日期"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="选课开始时间" required>
          <el-date-picker
            v-model="form.enrollmentOpens"
            type="datetime"
            placeholder="选择选课开始时间"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="选课结束时间" required>
          <el-date-picker
            v-model="form.enrollmentCloses"
            type="datetime"
            placeholder="选择选课结束时间"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.terms-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.hint-text {
  font-size: 13px;
  color: var(--cms-text-secondary);
}

.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.dialog-alert {
  margin-bottom: 12px;
}
</style>
