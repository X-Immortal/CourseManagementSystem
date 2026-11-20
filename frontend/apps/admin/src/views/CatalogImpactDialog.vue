<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import type { AxiosInstance } from 'axios';
import { ElMessage } from 'element-plus';
import { toApiClientError } from '@cms/shared';

interface AffectedStudent {
  studentId: number;
  username: string;
  displayName: string;
  major: string | null;
  entryYear: number | null;
  source: 'SELF' | 'ASSIGNED';
}

interface SectionImpactResponse {
  sectionId: number;
  courseCode: string;
  courseName: string;
  classCode: string;
  status: 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'CANCELLED';
  enrolledCount: number;
  assignedCount: number;
  selfCount: number;
  affectedStudents: AffectedStudent[];
}

const props = defineProps<{
  visible: boolean;
  mode: 'close' | 'cancel';
  apiClient: AxiosInstance;
  sectionId: number | null;
}>();

const emit = defineEmits<{
  'update:visible': [value: boolean];
  completed: [];
}>();

const loading = ref(false);
const submitting = ref(false);
const errorMessage = ref<string | null>(null);
const impact = ref<SectionImpactResponse | null>(null);
const reason = ref('');
const confirmed = ref(false);

const dialogTitle = computed(() =>
  props.mode === 'close' ? '结束选课 — 影响确认' : '停开教学班 — 影响清单与退选确认',
);

async function loadImpact(): Promise<void> {
  if (!props.sectionId) return;
  loading.value = true;
  errorMessage.value = null;
  impact.value = null;
  reason.value = '';
  confirmed.value = false;
  try {
    const { data } = await props.apiClient.get<SectionImpactResponse>(
      `/admin/sections/${props.sectionId}/impact`,
    );
    impact.value = data;
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loading.value = false;
  }
}

async function handleSubmit(): Promise<void> {
  if (!props.sectionId || submitting.value) return;
  if (!confirmed.value) {
    errorMessage.value = '请先勾选确认已核对影响范围';
    return;
  }
  if (props.mode === 'cancel' && !reason.value.trim()) {
    errorMessage.value = '停开教学班必须填写停开原因';
    return;
  }

  submitting.value = true;
  errorMessage.value = null;
  try {
    if (props.mode === 'close') {
      await props.apiClient.post(`/admin/sections/${props.sectionId}/close`, {
        reason: reason.value.trim(),
        confirmed: true,
      });
      ElMessage.success('已结束该教学班选课并写入审计日志');
    } else {
      const { data } = await props.apiClient.post<{ droppedCount: number }>(
        `/admin/sections/${props.sectionId}/cancel`,
        {
          reason: reason.value.trim(),
          confirmed: true,
        },
      );
      ElMessage.success(
        data.droppedCount > 0
          ? `教学班已停开，已退选 ${data.droppedCount} 名学生并记录日志`
          : '教学班已停开并记录日志',
      );
    }
    emit('update:visible', false);
    emit('completed');
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    submitting.value = false;
  }
}

watch(
  () => [props.visible, props.sectionId, props.mode],
  ([visible, id]) => {
    if (visible && id) {
      void loadImpact();
    }
  },
  { immediate: true },
);
</script>

<template>
  <el-dialog
    :model-value="props.visible"
    :title="dialogTitle"
    width="660px"
    destroy-on-close
    @update:model-value="(val: boolean) => emit('update:visible', val)"
  >
    <div v-loading="loading" class="impact-body">
      <el-alert
        v-if="errorMessage"
        type="error"
        show-icon
        :closable="false"
        :title="errorMessage"
      />

      <template v-if="impact">
        <el-alert
          :type="props.mode === 'cancel' ? 'error' : 'warning'"
          show-icon
          :closable="false"
          :title="
            props.mode === 'close'
              ? `结束选课后，${impact.courseCode} ${impact.courseName}（${impact.classCode}班）将停止学生自助选退，保留当前 ${impact.enrolledCount} 名已选学生。`
              : `停开后禁止物理删除，状态转为已停开；当前 ${impact.enrolledCount} 名有效已选学生（指选 ${impact.assignedCount} 人 / 自选 ${impact.selfCount} 人）将被批量标记为已退选并逐人写入审计日志。`
          "
        />

        <div v-if="impact.affectedStudents.length > 0" class="affected-section">
          <div class="affected-title">受影响已选学生清单（共 {{ impact.enrolledCount }} 人）</div>
          <el-table :data="impact.affectedStudents" border size="small" max-height="220">
            <el-table-column prop="username" label="学号 / 账号" width="120" />
            <el-table-column prop="displayName" label="姓名" width="110" />
            <el-table-column prop="major" label="专业" min-width="130">
              <template #default="{ row }">{{ row.major || '-' }}</template>
            </el-table-column>
            <el-table-column label="年级" width="80">
              <template #default="{ row }">
                {{ row.entryYear ? `${row.entryYear}级` : '-' }}
              </template>
            </el-table-column>
            <el-table-column label="来源" width="90">
              <template #default="{ row }">
                <el-tag :type="row.source === 'ASSIGNED' ? 'warning' : 'success'" size="small">
                  {{ row.source === 'ASSIGNED' ? '指选' : '自选' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <el-form label-position="top">
          <el-form-item
            :label="props.mode === 'cancel' ? '停开原因（必填，写入审计日志）' : '操作说明（可选）'"
            :required="props.mode === 'cancel'"
          >
            <el-input
              v-model="reason"
              type="textarea"
              :rows="2"
              maxlength="500"
              show-word-limit
              :placeholder="
                props.mode === 'cancel'
                  ? '例如：选课人数不足开班下限，经学院同意停开'
                  : '例如：补选已截止，锁定当前名单进入教学阶段'
              "
            />
          </el-form-item>
        </el-form>

        <el-checkbox v-model="confirmed">
          {{
            props.mode === 'cancel'
              ? `我已核对受影响学生清单（${impact.enrolledCount} 人），确认停开该教学班并执行退选与留痕`
              : `我已核对当前已选人数（${impact.enrolledCount} 人），确认结束该教学班选课`
          }}
        </el-checkbox>
      </template>
    </div>

    <template #footer>
      <el-button @click="emit('update:visible', false)">取消</el-button>
      <el-button
        :type="props.mode === 'cancel' ? 'danger' : 'warning'"
        :disabled="!confirmed || loading"
        :loading="submitting"
        @click="handleSubmit"
      >
        {{ props.mode === 'cancel' ? '确认停开并退选' : '确认结束选课' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.impact-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 140px;
}

.affected-section {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.affected-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--cms-text-primary);
}
</style>
