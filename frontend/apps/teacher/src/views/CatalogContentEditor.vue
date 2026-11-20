<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import type { AxiosInstance } from 'axios';
import { ElMessage } from 'element-plus';
import { toApiClientError } from '@cms/shared';

export interface TeacherSectionContentTarget {
  id: number;
  courseCode: string;
  courseName: string;
  classCode: string;
  status: 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'CANCELLED';
  syllabus: string;
  assessment: string;
  assessmentPending: boolean;
  calendar: string;
  contentUpdatedAt: string | null;
}

const props = defineProps<{
  apiClient: AxiosInstance;
  section: TeacherSectionContentTarget;
}>();

const emit = defineEmits<{
  saved: [];
}>();

const form = reactive({
  syllabus: '',
  assessment: '',
  calendar: '',
});

const saving = ref(false);
const errorMessage = ref<string | null>(null);

const isCancelled = computed(() => props.section.status === 'CANCELLED');
const willBePending = computed(() => form.assessment.trim().length === 0);

function syncFromProps(): void {
  form.syllabus = props.section.syllabus ?? '';
  form.assessment = props.section.assessment ?? '';
  form.calendar = props.section.calendar ?? '';
  errorMessage.value = null;
}

watch(
  () => [props.section.id, props.section.contentUpdatedAt],
  () => {
    syncFromProps();
  },
  { immediate: true },
);

async function handleSave(): Promise<void> {
  if (saving.value || isCancelled.value) return;
  saving.value = true;
  errorMessage.value = null;
  try {
    await props.apiClient.put(`/teacher/sections/${props.section.id}/content`, {
      syllabus: form.syllabus,
      assessment: form.assessment,
      calendar: form.calendar,
    });
    ElMessage.success('教学大纲、考核方式与周历已保存');
    emit('saved');
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    saving.value = false;
  }
}

function formatDateTime(value: string | null | undefined): string {
  if (!value) return '尚未更新';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString('zh-CN', { hour12: false });
}
</script>

<template>
  <div class="content-editor">
    <div class="content-meta-bar">
      <div class="content-meta-left">
        <span class="content-meta-label">最近更新时间：</span>
        <span class="cms-tabular">{{ formatDateTime(props.section.contentUpdatedAt) }}</span>
      </div>
      <el-tag :type="willBePending ? 'warning' : 'success'" size="small" effect="plain">
        {{ willBePending ? '考核方式留空：学生端将明示“待发布”' : '考核方式已填写' }}
      </el-tag>
    </div>

    <el-alert
      v-if="isCancelled"
      type="warning"
      show-icon
      :closable="false"
      title="该教学班已停开，当前教学内容为只读状态。"
    />

    <el-alert v-if="errorMessage" type="error" show-icon :closable="false" :title="errorMessage" />

    <el-form label-position="top" :disabled="isCancelled">
      <el-form-item label="考核方式与比例（留空则向学生显示“待发布”）">
        <el-input
          v-model="form.assessment"
          type="textarea"
          :rows="2"
          maxlength="2000"
          show-word-limit
          placeholder="例如：平时 30% · 项目 40% · 期末报告 30%"
        />
      </el-form-item>

      <el-form-item label="教学大纲">
        <el-input
          v-model="form.syllabus"
          type="textarea"
          :rows="4"
          maxlength="8000"
          show-word-limit
          placeholder="填写课程目标、核心模块、先修建议与作业要求"
        />
      </el-form-item>

      <el-form-item label="教学周历">
        <el-input
          v-model="form.calendar"
          type="textarea"
          :rows="4"
          maxlength="8000"
          show-word-limit
          placeholder="例如：第 1—4 周 需求调研；第 5—12 周 交互原型；第 13—18 周 评估"
        />
      </el-form-item>

      <div class="content-actions">
        <el-button type="primary" :loading="saving" :disabled="isCancelled" @click="handleSave">
          保存教学内容
        </el-button>
        <el-button :disabled="saving || isCancelled" @click="syncFromProps">
          还原未保存修改
        </el-button>
      </div>
    </el-form>
  </div>
</template>

<style scoped>
.content-editor {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.content-meta-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 10px 12px;
  background-color: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  font-size: 13px;
}

.content-meta-label {
  color: var(--cms-text-secondary);
}

.content-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}
</style>
