<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import type { AxiosInstance } from 'axios';
import { ElMessage } from 'element-plus';
import { toApiClientError } from '@cms/shared';

export interface AdminCourseItem {
  id: number;
  code: string;
  name: string;
  credits: number;
  department: string;
  category: string;
  description: string;
  sectionCount: number;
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
const courses = ref<AdminCourseItem[]>([]);

const keyword = ref('');
const department = ref('');
const category = ref('');

const dialogVisible = ref(false);
const editingId = ref<number | null>(null);
const formError = ref<string | null>(null);
const form = reactive({
  code: '',
  name: '',
  credits: 2,
  department: '',
  category: '',
  description: '',
});

const departmentOptions = computed(() =>
  Array.from(new Set(courses.value.map((c) => c.department))).sort(),
);
const categoryOptions = computed(() =>
  Array.from(new Set(courses.value.map((c) => c.category))).sort(),
);

async function loadCourses(): Promise<void> {
  loading.value = true;
  errorMessage.value = null;
  try {
    const params: Record<string, string> = {};
    if (keyword.value.trim()) params.keyword = keyword.value.trim();
    if (department.value) params.department = department.value;
    if (category.value) params.category = category.value;
    const { data } = await props.apiClient.get<AdminCourseItem[]>('/admin/courses', { params });
    courses.value = data;
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loading.value = false;
  }
}

function openCreate(): void {
  editingId.value = null;
  formError.value = null;
  form.code = '';
  form.name = '';
  form.credits = 2;
  form.department = '';
  form.category = '';
  form.description = '';
  dialogVisible.value = true;
}

function openEdit(row: AdminCourseItem): void {
  editingId.value = row.id;
  formError.value = null;
  form.code = row.code;
  form.name = row.name;
  form.credits = Number(row.credits);
  form.department = row.department;
  form.category = row.category;
  form.description = row.description;
  dialogVisible.value = true;
}

async function handleSave(): Promise<void> {
  if (saving.value) return;
  if (!form.code.trim() || !form.name.trim() || !form.department.trim() || !form.category.trim()) {
    formError.value = '请完整填写课程号、课程名称、开课单位和课程类别';
    return;
  }
  saving.value = true;
  formError.value = null;
  try {
    const payload = {
      code: form.code.trim(),
      name: form.name.trim(),
      credits: form.credits,
      department: form.department.trim(),
      category: form.category.trim(),
      description: form.description.trim(),
    };
    if (editingId.value === null) {
      await props.apiClient.post('/admin/courses', payload);
      ElMessage.success('课程已创建');
    } else {
      await props.apiClient.put(`/admin/courses/${editingId.value}`, payload);
      ElMessage.success('课程信息已更新');
    }
    dialogVisible.value = false;
    await loadCourses();
    emit('changed');
  } catch (error) {
    formError.value = toApiClientError(error).message;
  } finally {
    saving.value = false;
  }
}

onMounted(() => {
  void loadCourses();
});

defineExpose({ reload: loadCourses });
</script>

<template>
  <div class="courses-panel">
    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="keyword"
          placeholder="搜索课程号、课程名称或简介"
          clearable
          style="width: 240px"
          @keyup.enter="loadCourses"
          @clear="loadCourses"
        />
        <el-select
          v-model="department"
          placeholder="开课单位"
          clearable
          style="width: 150px"
          @change="loadCourses"
        >
          <el-option v-for="item in departmentOptions" :key="item" :label="item" :value="item" />
        </el-select>
        <el-select
          v-model="category"
          placeholder="课程类别"
          clearable
          style="width: 140px"
          @change="loadCourses"
        >
          <el-option v-for="item in categoryOptions" :key="item" :label="item" :value="item" />
        </el-select>
        <el-button :loading="loading" @click="loadCourses">查询</el-button>
      </div>

      <el-button type="primary" @click="openCreate">新建课程</el-button>
    </div>

    <el-alert v-if="errorMessage" type="error" show-icon :closable="false" :title="errorMessage" />

    <el-table
      v-loading="loading"
      :data="courses"
      border
      stripe
      size="small"
      empty-text="暂无匹配的课程目录记录"
    >
      <el-table-column prop="code" label="课程号" width="130">
        <template #default="{ row }">
          <span class="cms-mono">{{ row.code }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="name" label="课程名称" min-width="160" />
      <el-table-column prop="credits" label="学分" width="80" align="center">
        <template #default="{ row }">
          <span class="cms-tabular">{{ row.credits }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="department" label="开课单位" width="130" />
      <el-table-column prop="category" label="类别" width="110" />
      <el-table-column prop="sectionCount" label="关联班数" width="90" align="center">
        <template #default="{ row }">
          <span class="cms-tabular">{{ row.sectionCount }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="description" label="简介" min-width="220" show-overflow-tooltip />
      <el-table-column label="操作" width="90" fixed="right" align="center">
        <template #default="{ row }">
          <el-button type="primary" link size="small" @click="openEdit(row)">编辑</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId === null ? '新建课程' : '编辑课程目录'"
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

      <el-form label-width="96px">
        <el-form-item label="课程号" required>
          <el-input v-model="form.code" placeholder="如 25000340（同名不同号独立维护）" />
        </el-form-item>
        <el-form-item label="课程名称" required>
          <el-input v-model="form.name" placeholder="课程名称" />
        </el-form-item>
        <el-form-item label="学分" required>
          <el-input-number v-model="form.credits" :min="0" :max="20" :step="0.25" :precision="2" />
        </el-form-item>
        <el-form-item label="开课单位" required>
          <el-input v-model="form.department" placeholder="如 软件学院" />
        </el-form-item>
        <el-form-item label="课程类别" required>
          <el-input v-model="form.category" placeholder="如 专业核心 / 专业选修 / 通识选修" />
        </el-form-item>
        <el-form-item label="课程简介">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="2000" />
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
.courses-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.filters {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.dialog-alert {
  margin-bottom: 12px;
}
</style>
