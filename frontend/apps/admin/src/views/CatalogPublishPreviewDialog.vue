<script setup lang="ts">
import { ref, watch } from 'vue';
import type { AxiosInstance } from 'axios';
import { ElMessage } from 'element-plus';
import { toApiClientError } from '@cms/shared';

interface ScheduleConflictItem {
  conflictType: 'TEACHER' | 'ROOM';
  conflictSectionId: number;
  courseCode: string;
  courseName: string;
  classCode: string;
  teacherName: string;
  campus: string;
  room: string;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  overlapWeeks: number[];
  summary: string;
}

interface StudentViewPreview {
  sectionId: number;
  courseCode: string;
  courseName: string;
  credits: number;
  department: string;
  category: string;
  classCode: string;
  teacherName: string;
  campus: string;
  enrolledCount: number;
  capacity: number;
  remainingSeats: number;
  timeKind: 'FIXED' | 'FLEXIBLE' | 'UNSCHEDULED';
  timeKindLabel: string;
  meetingSummaries: string[];
  scheduleNotice: string;
  assessmentSummary: string;
  assessmentPending: boolean;
  eligibilitySummary: string;
  windowSummary: string;
  contentUpdatedAt: string | null;
}

interface PublishPreviewResponse {
  sectionId: number;
  currentStatus: 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'CANCELLED';
  canPublish: boolean;
  blockers: string[];
  warnings: string[];
  teacherConflicts: ScheduleConflictItem[];
  roomConflicts: ScheduleConflictItem[];
  studentPreview: StudentViewPreview;
}

const props = defineProps<{
  visible: boolean;
  apiClient: AxiosInstance;
  sectionId: number | null;
}>();

const emit = defineEmits<{
  'update:visible': [value: boolean];
  published: [];
}>();

const loading = ref(false);
const publishing = ref(false);
const errorMessage = ref<string | null>(null);
const preview = ref<PublishPreviewResponse | null>(null);

async function loadPreview(): Promise<void> {
  if (!props.sectionId) return;
  loading.value = true;
  errorMessage.value = null;
  preview.value = null;
  try {
    const { data } = await props.apiClient.get<PublishPreviewResponse>(
      `/admin/sections/${props.sectionId}/publish-preview`,
    );
    preview.value = data;
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loading.value = false;
  }
}

async function handlePublish(): Promise<void> {
  if (!props.sectionId || publishing.value) return;
  publishing.value = true;
  errorMessage.value = null;
  try {
    await props.apiClient.post(`/admin/sections/${props.sectionId}/publish`);
    ElMessage.success('教学班已通过核查并正式发布');
    emit('update:visible', false);
    emit('published');
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
    await loadPreview();
  } finally {
    publishing.value = false;
  }
}

watch(
  () => [props.visible, props.sectionId],
  ([visible, id]) => {
    if (visible && id) {
      void loadPreview();
    }
  },
  { immediate: true },
);
</script>

<template>
  <el-dialog
    :model-value="props.visible"
    title="发布前冲突核查与学生视角预览"
    width="780px"
    destroy-on-close
    @update:model-value="(val: boolean) => emit('update:visible', val)"
  >
    <div v-loading="loading" class="preview-body">
      <el-alert
        v-if="errorMessage"
        type="error"
        show-icon
        :closable="false"
        :title="errorMessage"
      />

      <template v-if="preview">
        <el-alert
          :type="preview.canPublish ? 'success' : 'error'"
          show-icon
          :closable="false"
          :title="
            preview.canPublish
              ? '发布前校验通过：未发现教师时段冲突或教室时段冲突，可正式发布。'
              : '存在发布阻塞项，请先调整排课或基础配置后再发布。'
          "
        />

        <div v-if="preview.blockers.length > 0" class="check-section">
          <h4 class="check-title danger-text">阻塞原因</h4>
          <ul class="check-list">
            <li v-for="(item, idx) in preview.blockers" :key="idx">{{ item }}</li>
          </ul>
        </div>

        <div v-if="preview.teacherConflicts.length > 0" class="check-section">
          <h4 class="check-title danger-text">任课教师时段冲突（基于生效课表视图）</h4>
          <el-table :data="preview.teacherConflicts" border size="small">
            <el-table-column prop="courseCode" label="冲突课号" width="110" />
            <el-table-column prop="courseName" label="冲突课程" min-width="140" />
            <el-table-column prop="classCode" label="班号" width="70" />
            <el-table-column prop="summary" label="重叠明细" min-width="260" />
          </el-table>
        </div>

        <div v-if="preview.roomConflicts.length > 0" class="check-section">
          <h4 class="check-title danger-text">教室时段冲突（基于生效课表视图）</h4>
          <el-table :data="preview.roomConflicts" border size="small">
            <el-table-column prop="room" label="教室" width="110" />
            <el-table-column prop="courseName" label="占用课程" min-width="140" />
            <el-table-column prop="teacherName" label="教师" width="90" />
            <el-table-column prop="summary" label="重叠明细" min-width="260" />
          </el-table>
        </div>

        <div v-if="preview.warnings.length > 0" class="check-section">
          <h4 class="check-title warning-text">发布提示（不阻断发布）</h4>
          <ul class="check-list">
            <li v-for="(item, idx) in preview.warnings" :key="idx">{{ item }}</li>
          </ul>
        </div>

        <div class="student-preview-card">
          <div class="preview-card-header">
            <div>
              <span class="preview-badge">学生端视角预览</span>
              <h3 class="preview-course-title">
                <span class="cms-mono">{{ preview.studentPreview.courseCode }}</span>
                {{ preview.studentPreview.courseName }}（{{ preview.studentPreview.classCode }}班）
              </h3>
            </div>
            <el-tag type="primary" effect="plain">
              余量 {{ preview.studentPreview.remainingSeats }} /
              {{ preview.studentPreview.capacity }}
            </el-tag>
          </div>

          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="任课教师">
              {{ preview.studentPreview.teacherName }}
            </el-descriptions-item>
            <el-descriptions-item label="校区与学分">
              {{ preview.studentPreview.campus }} · {{ preview.studentPreview.credits }} 学分
            </el-descriptions-item>
            <el-descriptions-item label="单位与类别">
              {{ preview.studentPreview.department }} / {{ preview.studentPreview.category }}
            </el-descriptions-item>
            <el-descriptions-item label="面向对象">
              {{ preview.studentPreview.eligibilitySummary }}
            </el-descriptions-item>
            <el-descriptions-item label="上课安排" :span="2">
              <div v-for="(line, idx) in preview.studentPreview.meetingSummaries" :key="idx">
                {{ line }}
              </div>
              <div class="notice-text">{{ preview.studentPreview.scheduleNotice }}</div>
            </el-descriptions-item>
            <el-descriptions-item label="考核摘要" :span="2">
              <el-tag
                v-if="preview.studentPreview.assessmentPending"
                type="warning"
                size="small"
                effect="plain"
              >
                待发布
              </el-tag>
              <span v-else>{{ preview.studentPreview.assessmentSummary }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="选退时间窗" :span="2">
              {{ preview.studentPreview.windowSummary }}
            </el-descriptions-item>
          </el-descriptions>
        </div>
      </template>
    </div>

    <template #footer>
      <el-button @click="emit('update:visible', false)">关闭</el-button>
      <el-button
        v-if="preview?.currentStatus === 'DRAFT'"
        type="primary"
        :disabled="!preview?.canPublish"
        :loading="publishing"
        @click="handlePublish"
      >
        确认发布教学班
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.preview-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 160px;
}

.check-section {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.check-title {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
}

.danger-text {
  color: #b91c1c;
}

.warning-text {
  color: #b45309;
}

.check-list {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
}

.student-preview-card {
  padding: 14px;
  background-color: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-strong);
  border-radius: 6px;
}

.preview-card-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.preview-badge {
  display: inline-block;
  padding: 2px 6px;
  margin-bottom: 4px;
  font-size: 11px;
  font-weight: 600;
  color: var(--cms-primary);
  background-color: var(--cms-primary-soft);
  border-radius: 3px;
}

.preview-course-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.notice-text {
  margin-top: 4px;
  font-size: 12px;
  color: var(--cms-text-secondary);
}
</style>
