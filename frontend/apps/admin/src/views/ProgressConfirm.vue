<script setup lang="ts">
import { ref, watch } from 'vue';
import { toApiClientError, type PortalAuthModule } from '@cms/shared';
import type { AdminResultItem, AdminResultWorkspace } from './progress-types';
export type ResultAction = 'confirm' | 'return' | 'correct' | 'direct';
const props = defineProps<{
  action: ResultAction;
  record: AdminResultItem | null;
  workspace: AdminResultWorkspace;
  authModule: PortalAuthModule;
}>();
const visible = defineModel<boolean>({ required: true });
const emit = defineEmits<{ saved: [] }>();
const titles = {
  confirm: '确认修读结果',
  return: '退回教师修改',
  correct: '更正已确认记录',
  direct: '直接登记修读结果',
};
const form = ref(defaults());
const error = ref(''),
  busy = ref(false);
function defaults() {
  const r = props.record;
  return {
    studentId: r?.studentId,
    courseId: r?.courseId,
    termId: r?.termId ?? props.workspace.terms[0]?.id,
    gradeLabel: r?.gradeLabel ?? '',
    score: r?.score ?? undefined,
    passed: r?.passed ?? true,
    recognizedCredits: r?.recognizedCredits ?? r?.suggestedRecognizedCredits ?? 0,
    categoryId: r?.categoryId ?? r?.suggestedCategoryId ?? undefined,
    recognitionStatus: r?.recognitionStatus ?? 'NORMAL',
    recognitionRule: r?.recognitionRule || r?.suggestedRecognitionRule || '',
    pendingReason: r?.pendingReason ?? '',
    reason: '',
    reviewNote: '',
  };
}
watch(visible, (v) => {
  if (v) {
    form.value = defaults();
    error.value = '';
  }
});
async function save() {
  if (busy.value) return;
  const f = form.value;
  error.value = '';
  if (props.action === 'return' && !f.reviewNote.trim()) {
    error.value = '请填写退回原因。';
    return;
  }
  if (props.action === 'correct' && !f.reason.trim()) {
    error.value = '请填写更正原因。';
    return;
  }
  if (
    (props.action === 'direct' || props.action === 'correct') &&
    !f.gradeLabel.trim() &&
    f.score == null
  ) {
    error.value = '请填写分数或考核等级。';
    return;
  }
  if (props.action === 'direct' && (!f.courseId || !f.studentId || !f.termId)) {
    error.value = '请选择学生、学期和课程。';
    return;
  }
  const base = '/admin/progress/results';
  const id = props.record?.resultId;
  busy.value = true;
  try {
    const common = {
      recognizedCredits: f.passed ? f.recognizedCredits : 0,
      categoryId: f.categoryId ?? null,
      recognitionStatus: f.recognitionStatus,
      recognitionRule: f.recognitionRule,
      pendingReason: f.pendingReason,
    };
    const grade = {
      gradeLabel: f.gradeLabel.trim() || String(f.score),
      score: f.score ?? null,
      passed: f.passed,
    };
    if (props.action === 'return')
      await props.authModule.apiClient.post(base + '/' + id + '/return', {
        reviewNote: f.reviewNote,
      });
    else if (props.action === 'direct')
      await props.authModule.apiClient.post(base, {
        ...common,
        ...grade,
        studentId: f.studentId,
        termId: f.termId,
        courseId: f.courseId,
        reviewNote: f.reviewNote,
      });
    else if (props.action === 'correct')
      await props.authModule.apiClient.post(base + '/' + id + '/correct', {
        ...common,
        ...grade,
        reason: f.reason,
      });
    else
      await props.authModule.apiClient.post(base + '/' + id + '/confirm', {
        ...common,
        reviewNote: f.reviewNote,
      });
    visible.value = false;
    emit('saved');
  } catch (e) {
    error.value = toApiClientError(e).message;
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <el-dialog
    v-model="visible"
    :title="titles[action]"
    width="min(600px,96vw)"
    :close-on-click-modal="false"
  >
    <p v-if="record">
      <strong>{{ record.studentName }} · {{ record.courseName }}</strong> ·
      {{ record.courseCode }} · {{ record.termName }} · 成绩 {{ record.gradeLabel || record.score }}
    </p>
    <el-form label-position="top" @submit.prevent="save"
      ><template v-if="action === 'direct'"
        ><el-form-item label="学生"
          ><el-select v-model="form.studentId" filterable aria-label="选择学生"
            ><el-option
              v-for="s in workspace.students"
              :key="s.id"
              :value="s.id"
              :label="s.displayName + ' · ' + s.username" /></el-select></el-form-item
        ><el-form-item label="修读学期"
          ><el-select v-model="form.termId"
            ><el-option
              v-for="t in workspace.terms"
              :key="t.id"
              :label="t.name"
              :value="t.id" /></el-select></el-form-item
        ><el-form-item label="课程"
          ><el-select v-model="form.courseId" filterable
            ><el-option
              v-for="c in workspace.courses"
              :key="c.id"
              :value="c.id"
              :label="c.code + ' · ' + c.name" /></el-select></el-form-item
      ></template>
      <template v-if="action === 'correct' || action === 'direct'"
        ><div class="pair">
          <el-form-item label="分数"
            ><el-input-number
              v-model="form.score"
              :min="0"
              :max="100"
              :precision="2"
              :controls="false" /></el-form-item
          ><el-form-item label="考核等级"
            ><el-input v-model="form.gradeLabel" maxlength="32" placeholder="如 85、合格"
          /></el-form-item>
        </div>
        <el-form-item label="考核结果"
          ><el-radio-group v-model="form.passed"
            ><el-radio :value="true">通过</el-radio
            ><el-radio :value="false">未通过</el-radio></el-radio-group
          ></el-form-item
        ></template
      >
      <template v-if="action !== 'return'"
        ><div class="pair">
          <el-form-item label="认定学分"
            ><el-input-number
              v-model="form.recognizedCredits"
              :min="0"
              :max="30"
              :precision="2"
              :step="0.25" /></el-form-item
          ><el-form-item label="认定状态"
            ><el-select v-model="form.recognitionStatus"
              ><el-option label="按类别计入" value="NORMAL" /><el-option
                label="待认定"
                value="PENDING_RECOGNITION" /></el-select
          ></el-form-item>
        </div>
        <el-form-item label="计入类别"
          ><el-select
            v-model="form.categoryId"
            clearable
            filterable
            placeholder="未指定时单列待认定"
            ><el-option
              v-for="c in workspace.categories"
              :key="c.id"
              :label="c.programName + ' · ' + c.fullPath"
              :value="c.id" /></el-select></el-form-item
        ><el-form-item label="认定依据"
          ><el-input v-model="form.recognitionRule" maxlength="300" /></el-form-item
        ><el-form-item
          v-if="form.recognitionStatus === 'PENDING_RECOGNITION' || !form.categoryId"
          label="待认定原因"
          ><el-input v-model="form.pendingReason" maxlength="300" /></el-form-item
      ></template>
      <el-form-item v-if="action === 'correct'" label="更正原因" required
        ><el-input v-model="form.reason" type="textarea" maxlength="300"
      /></el-form-item>
      <el-form-item
        v-else
        :label="action === 'return' ? '退回原因' : '复核意见'"
        :required="action === 'return'"
        ><el-input v-model="form.reviewNote" type="textarea" maxlength="300"
      /></el-form-item>
      <el-alert v-if="error" type="error" :title="error" :closable="false"
    /></el-form>
    <template #footer
      ><el-button :disabled="busy" @click="visible = false">取消</el-button
      ><el-button type="primary" :loading="busy" @click="save">{{
        titles[action]
      }}</el-button></template
    ></el-dialog
  >
</template>
<style scoped>
.pair {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.el-input-number {
  max-width: 100%;
}
</style>
