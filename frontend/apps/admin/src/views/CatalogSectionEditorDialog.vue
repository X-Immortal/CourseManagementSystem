<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import type { AxiosInstance } from 'axios';
import { ElMessage } from 'element-plus';
import { toApiClientError } from '@cms/shared';

export interface TeacherOption {
  id: number;
  username: string;
  displayName: string;
}

export interface CourseOption {
  id: number;
  code: string;
  name: string;
  credits: number;
}

export interface SectionMeetingItem {
  id: number | null;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  weeks: number[];
  room: string;
  formatted: string;
}

export interface EditableSection {
  id: number;
  courseId: number;
  termId: number;
  teacherId: number;
  classCode: string;
  campus: string;
  capacity: number;
  enrolledCount: number;
  requiredMajor: string | null;
  requiredYear: number | null;
  addDeadline: string | null;
  dropDeadline: string | null;
  timeKind: 'FIXED' | 'FLEXIBLE' | 'UNSCHEDULED';
  status: 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'CANCELLED';
  meetings: SectionMeetingItem[];
}

interface MeetingDraft {
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  weeksText: string;
  room: string;
}

const props = defineProps<{
  visible: boolean;
  apiClient: AxiosInstance;
  termId: number;
  termWeekCount: number;
  courses: CourseOption[];
  teachers: TeacherOption[];
  section: EditableSection | null;
}>();

const emit = defineEmits<{
  'update:visible': [value: boolean];
  saved: [];
}>();

const saving = ref(false);
const formError = ref<string | null>(null);

const form = reactive({
  courseId: undefined as number | undefined,
  teacherId: undefined as number | undefined,
  classCode: '01',
  campus: '鼓楼',
  capacity: 40,
  requiredMajor: '',
  requiredYear: undefined as number | undefined,
  addDeadline: '' as string,
  dropDeadline: '' as string,
  timeKind: 'FIXED' as 'FIXED' | 'FLEXIBLE' | 'UNSCHEDULED',
  meetings: [] as MeetingDraft[],
});

const isEdit = computed(() => props.section !== null);
const isPublishedOrClosed = computed(
  () => props.section !== null && props.section.status !== 'DRAFT',
);
const scheduleLockedByEnrollment = computed(
  () => isPublishedOrClosed.value && (props.section?.enrolledCount ?? 0) > 0,
);
const minCapacity = computed(() => Math.max(1, props.section?.enrolledCount ?? 1));

const weekdayOptions = [
  { value: 1, label: '周一' },
  { value: 2, label: '周二' },
  { value: 3, label: '周三' },
  { value: 4, label: '周四' },
  { value: 5, label: '周五' },
  { value: 6, label: '周六' },
  { value: 7, label: '周日' },
];

function formatWeeksToText(weeks: number[]): string {
  const sorted = Array.from(new Set(weeks)).sort((a, b) => a - b);
  if (sorted.length === 0) return '';
  const ranges: string[] = [];
  let start = sorted[0]!;
  let prev = start;
  for (let i = 1; i < sorted.length; i += 1) {
    const curr = sorted[i]!;
    if (curr === prev + 1) {
      prev = curr;
    } else {
      ranges.push(start === prev ? String(start) : `${start}-${prev}`);
      start = curr;
      prev = curr;
    }
  }
  ranges.push(start === prev ? String(start) : `${start}-${prev}`);
  return ranges.join(',');
}

function parseWeeksText(text: string, maxWeek: number): number[] {
  const tokens = text
    .replace(/[，、]/g, ',')
    .replace(/[—~]/g, '-')
    .split(',')
    .map((s: string) => s.trim())
    .filter(Boolean);

  if (tokens.length === 0) {
    throw new Error('请填写上课周次，例如 1-16 或 1,3,5,7');
  }

  const weeks = new Set<number>();
  for (const token of tokens) {
    if (token.includes('-')) {
      const parts = token.split('-').map((p: string) => Number(p.trim()));
      if (parts.length !== 2 || !Number.isInteger(parts[0]) || !Number.isInteger(parts[1])) {
        throw new Error(`无法解析周次范围：${token}`);
      }
      const [start, end] = parts as [number, number];
      if (start < 1 || end > maxWeek || start > end) {
        throw new Error(`周次范围 ${token} 须在 1 到 ${maxWeek} 之间`);
      }
      for (let w = start; w <= end; w += 1) {
        weeks.add(w);
      }
    } else {
      const w = Number(token);
      if (!Number.isInteger(w) || w < 1 || w > maxWeek) {
        throw new Error(`周次 ${token} 须为 1 到 ${maxWeek} 之间的整数`);
      }
      weeks.add(w);
    }
  }
  return Array.from(weeks).sort((a, b) => a - b);
}

function applyWeekPreset(index: number, mode: 'all' | 'odd' | 'even'): void {
  const draft = form.meetings[index];
  if (!draft) return;
  const max = Math.max(1, props.termWeekCount);
  if (mode === 'all') {
    draft.weeksText = `1-${max}`;
  } else {
    const list: number[] = [];
    for (let w = 1; w <= max; w += 1) {
      if ((mode === 'odd' && w % 2 === 1) || (mode === 'even' && w % 2 === 0)) {
        list.push(w);
      }
    }
    draft.weeksText = list.join(',');
  }
}

function addMeetingRow(): void {
  form.meetings.push({
    weekday: 1,
    firstPeriod: 1,
    lastPeriod: 2,
    weeksText: `1-${Math.max(1, props.termWeekCount)}`,
    room: '',
  });
}

function removeMeetingRow(index: number): void {
  form.meetings.splice(index, 1);
}

function initForm(): void {
  formError.value = null;
  if (props.section) {
    form.courseId = props.section.courseId;
    form.teacherId = props.section.teacherId;
    form.classCode = props.section.classCode;
    form.campus = props.section.campus;
    form.capacity = props.section.capacity;
    form.requiredMajor = props.section.requiredMajor ?? '';
    form.requiredYear = props.section.requiredYear ?? undefined;
    form.addDeadline = props.section.addDeadline ?? '';
    form.dropDeadline = props.section.dropDeadline ?? '';
    form.timeKind = props.section.timeKind;
    form.meetings = props.section.meetings.map((m) => ({
      weekday: m.weekday,
      firstPeriod: m.firstPeriod,
      lastPeriod: m.lastPeriod,
      weeksText: formatWeeksToText(m.weeks),
      room: m.room,
    }));
  } else {
    form.courseId = props.courses[0]?.id;
    form.teacherId = props.teachers[0]?.id;
    form.classCode = '01';
    form.campus = '鼓楼';
    form.capacity = 40;
    form.requiredMajor = '';
    form.requiredYear = undefined;
    form.addDeadline = '';
    form.dropDeadline = '';
    form.timeKind = 'FIXED';
    form.meetings = [
      {
        weekday: 1,
        firstPeriod: 1,
        lastPeriod: 2,
        weeksText: `1-${Math.max(1, props.termWeekCount)}`,
        room: '',
      },
    ];
  }
}

watch(
  () => [props.visible, props.section?.id],
  ([visible]) => {
    if (visible) {
      initForm();
    }
  },
  { immediate: true },
);

async function handleSave(): Promise<void> {
  if (saving.value) return;
  formError.value = null;

  if (!form.courseId || !form.teacherId || !form.classCode.trim() || !form.campus.trim()) {
    formError.value = '请完整填写课程、任课教师、班号与校区';
    return;
  }

  let parsedMeetings: Array<{
    weekday: number;
    firstPeriod: number;
    lastPeriod: number;
    weeks: number[];
    room: string;
  }> = [];

  if (form.timeKind === 'FIXED') {
    try {
      parsedMeetings = form.meetings.map((m, idx) => {
        if (m.firstPeriod > m.lastPeriod) {
          throw new Error(`第 ${idx + 1} 段安排的开始节次不能大于结束节次`);
        }
        if (!m.room.trim()) {
          throw new Error(`第 ${idx + 1} 段安排的教室不能为空`);
        }
        return {
          weekday: m.weekday,
          firstPeriod: m.firstPeriod,
          lastPeriod: m.lastPeriod,
          weeks: parseWeeksText(m.weeksText, props.termWeekCount),
          room: m.room.trim(),
        };
      });
    } catch (err) {
      formError.value = err instanceof Error ? err.message : '上课安排格式有误';
      return;
    }
  }

  saving.value = true;
  try {
    const payload = {
      courseId: form.courseId,
      termId: props.section?.termId ?? props.termId,
      teacherId: form.teacherId,
      classCode: form.classCode.trim(),
      campus: form.campus.trim(),
      capacity: form.capacity,
      requiredMajor: form.requiredMajor.trim() || null,
      requiredYear: form.requiredYear ?? null,
      addDeadline: form.addDeadline ? new Date(form.addDeadline).toISOString() : null,
      dropDeadline: form.dropDeadline ? new Date(form.dropDeadline).toISOString() : null,
      timeKind: form.timeKind,
      meetings: parsedMeetings,
    };

    if (props.section) {
      await props.apiClient.put(`/admin/sections/${props.section.id}`, payload);
      ElMessage.success('教学班配置已保存');
    } else {
      await props.apiClient.post('/admin/sections', payload);
      ElMessage.success('教学班草稿已创建');
    }
    emit('update:visible', false);
    emit('saved');
  } catch (error) {
    formError.value = toApiClientError(error).message;
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <el-dialog
    :model-value="props.visible"
    :title="isEdit ? '编辑教学班与排课配置' : '新建教学班（草稿）'"
    width="760px"
    destroy-on-close
    @update:model-value="(val: boolean) => emit('update:visible', val)"
  >
    <el-alert
      v-if="scheduleLockedByEnrollment"
      type="warning"
      show-icon
      :closable="false"
      :title="`该班已有 ${props.section?.enrolledCount ?? 0} 名已选学生：仅可调整容量（不低于已选人数）、面向对象资格及逐班选退截止时间；上课时间与地点变更请走独立教学变更模块。`"
      class="dialog-alert"
    />

    <el-alert
      v-if="formError"
      type="error"
      show-icon
      :closable="false"
      :title="formError"
      class="dialog-alert"
    />

    <el-form label-width="108px" size="small">
      <div class="form-grid">
        <el-form-item label="所属课程" required>
          <el-select
            v-model="form.courseId"
            filterable
            :disabled="isPublishedOrClosed"
            placeholder="选择课程"
            style="width: 100%"
          >
            <el-option
              v-for="c in props.courses"
              :key="c.id"
              :label="`${c.code} · ${c.name}（${c.credits}学分）`"
              :value="c.id"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="任课教师" required>
          <el-select v-model="form.teacherId" filterable placeholder="选择教师" style="width: 100%">
            <el-option
              v-for="t in props.teachers"
              :key="t.id"
              :label="`${t.displayName} (${t.username})`"
              :value="t.id"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="教学班号" required>
          <el-input v-model="form.classCode" placeholder="如 01" />
        </el-form-item>

        <el-form-item label="开课校区" required>
          <el-select
            v-model="form.campus"
            filterable
            allow-create
            default-first-option
            :disabled="scheduleLockedByEnrollment"
            style="width: 100%"
          >
            <el-option label="鼓楼" value="鼓楼" />
            <el-option label="仙林" value="仙林" />
            <el-option label="苏州" value="苏州" />
          </el-select>
        </el-form-item>

        <el-form-item label="容量上限" required>
          <el-input-number v-model="form.capacity" :min="minCapacity" :max="1000" />
        </el-form-item>

        <el-form-item label="排课类型" required>
          <el-select
            v-model="form.timeKind"
            :disabled="scheduleLockedByEnrollment"
            style="width: 100%"
          >
            <el-option label="固定时段 (FIXED)" value="FIXED" />
            <el-option label="自由时间 (FLEXIBLE)" value="FLEXIBLE" />
            <el-option label="时间待确认 (UNSCHEDULED)" value="UNSCHEDULED" />
          </el-select>
        </el-form-item>

        <el-form-item label="限制专业">
          <el-input v-model="form.requiredMajor" clearable placeholder="留空表示不限专业" />
        </el-form-item>

        <el-form-item label="限制年级">
          <el-input-number
            v-model="form.requiredYear"
            :min="2000"
            :max="2100"
            controls-position="right"
            placeholder="留空不限"
          />
        </el-form-item>

        <el-form-item label="单班补选截止">
          <el-date-picker
            v-model="form.addDeadline"
            type="datetime"
            clearable
            placeholder="默认沿用学期选课截止"
            style="width: 100%"
          />
        </el-form-item>

        <el-form-item label="单班退选截止">
          <el-date-picker
            v-model="form.dropDeadline"
            type="datetime"
            clearable
            placeholder="默认沿用学期选课截止"
            style="width: 100%"
          />
        </el-form-item>
      </div>

      <div v-if="form.timeKind === 'FIXED'" class="meetings-box">
        <div class="meetings-header">
          <strong>多段上课安排（本学期 1—{{ props.termWeekCount }} 周）</strong>
          <el-button
            size="small"
            plain
            :disabled="scheduleLockedByEnrollment"
            @click="addMeetingRow"
          >
            + 添加上课片段
          </el-button>
        </div>

        <div v-if="form.meetings.length === 0" class="meetings-empty">
          当前未添加上课片段（草稿可暂存，发布前须至少配置 1 段）。
        </div>

        <div v-for="(meeting, idx) in form.meetings" :key="idx" class="meeting-row">
          <div class="meeting-row-top">
            <el-select
              v-model="meeting.weekday"
              :disabled="scheduleLockedByEnrollment"
              style="width: 92px"
            >
              <el-option
                v-for="w in weekdayOptions"
                :key="w.value"
                :label="w.label"
                :value="w.value"
              />
            </el-select>
            <span>第</span>
            <el-input-number
              v-model="meeting.firstPeriod"
              :min="1"
              :max="12"
              :disabled="scheduleLockedByEnrollment"
              controls-position="right"
              style="width: 78px"
            />
            <span>至</span>
            <el-input-number
              v-model="meeting.lastPeriod"
              :min="1"
              :max="12"
              :disabled="scheduleLockedByEnrollment"
              controls-position="right"
              style="width: 78px"
            />
            <span>节</span>
            <el-input
              v-model="meeting.room"
              :disabled="scheduleLockedByEnrollment"
              placeholder="教室（如 南园 204）"
              style="flex: 1; min-width: 140px"
            />
            <el-button
              type="danger"
              link
              size="small"
              :disabled="scheduleLockedByEnrollment"
              @click="removeMeetingRow(idx)"
            >
              移除
            </el-button>
          </div>

          <div class="meeting-row-bottom">
            <el-input
              v-model="meeting.weeksText"
              :disabled="scheduleLockedByEnrollment"
              placeholder="周次：如 1-16 或 1,3,5,7"
              style="flex: 1"
            />
            <el-button
              size="small"
              text
              :disabled="scheduleLockedByEnrollment"
              @click="applyWeekPreset(idx, 'all')"
            >
              全周
            </el-button>
            <el-button
              size="small"
              text
              :disabled="scheduleLockedByEnrollment"
              @click="applyWeekPreset(idx, 'odd')"
            >
              单周
            </el-button>
            <el-button
              size="small"
              text
              :disabled="scheduleLockedByEnrollment"
              @click="applyWeekPreset(idx, 'even')"
            >
              双周
            </el-button>
          </div>
        </div>
      </div>
    </el-form>

    <template #footer>
      <el-button @click="emit('update:visible', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.dialog-alert {
  margin-bottom: 12px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}

.meetings-box {
  margin-top: 8px;
  padding: 12px;
  background-color: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.meetings-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
}

.meetings-empty {
  font-size: 12px;
  color: var(--cms-text-muted);
}

.meeting-row {
  padding: 10px;
  background-color: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.meeting-row-top,
.meeting-row-bottom {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

@media (max-width: 720px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
