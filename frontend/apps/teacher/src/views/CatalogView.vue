<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { toApiClientError, type PortalAuthModule } from '@cms/shared';
import { teacherAuthModule } from '../router';
import CatalogContentEditor from './CatalogContentEditor.vue';
import CatalogRosterPanel from './CatalogRosterPanel.vue';

interface TermSummary {
  id: number;
  name: string;
  weekCount: number;
  startsOn: string;
  enrollmentOpens: string;
  enrollmentCloses: string;
}

interface MeetingDto {
  id: number;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  weeks: number[];
  room: string;
  formatted: string;
}

interface EffectiveMeetingSummary {
  meetingId: number;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  weeks: number[];
  room: string;
  adjusted: boolean;
  formatted: string;
}

interface TeacherSectionItem {
  id: number;
  courseId: number;
  courseCode: string;
  courseName: string;
  credits: number;
  department: string;
  category: string;
  courseDescription: string;
  termId: number;
  termName: string;
  teacherId: number;
  teacherUsername: string;
  teacherName: string;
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
  syllabus: string;
  assessment: string;
  assessmentPending: boolean;
  calendar: string;
  contentUpdatedAt: string | null;
  meetings: MeetingDto[];
  effectiveMeetings: EffectiveMeetingSummary[];
}

const props = defineProps<{
  authModule?: PortalAuthModule;
}>();

const activeAuthModule = props.authModule ?? teacherAuthModule;
const apiClient = activeAuthModule.apiClient;
const route = useRoute();
const router = useRouter();

const terms = ref<TermSummary[]>([]);
const selectedTermId = ref<number | undefined>(Number(route.query.termId) || undefined);
const sections = ref<TeacherSectionItem[]>([]);
const selectedSectionId = ref<number | null>(null);
const activeTab = ref<'roster' | 'content'>(route.path.includes('syllabus') ? 'content' : 'roster');

const loadingTerms = ref(false);
const loadingSections = ref(false);
const errorMessage = ref<string | null>(null);

const selectedSection = computed(
  () => sections.value.find((item) => item.id === selectedSectionId.value) ?? null,
);

const totalEnrolled = computed(() =>
  sections.value.reduce((sum, item) => sum + item.enrolledCount, 0),
);

const pendingAssessmentCount = computed(
  () =>
    sections.value.filter((item) => item.status !== 'CANCELLED' && item.assessmentPending).length,
);

async function loadTerms(): Promise<void> {
  loadingTerms.value = true;
  errorMessage.value = null;
  try {
    const { data } = await apiClient.get<TermSummary[]>('/terms');
    terms.value = data;
    if (data.length > 0 && selectedTermId.value === undefined) {
      selectedTermId.value = data[0]?.id;
    }
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loadingTerms.value = false;
  }
}

async function loadSections(): Promise<void> {
  loadingSections.value = true;
  errorMessage.value = null;
  try {
    const params: Record<string, number> = {};
    if (selectedTermId.value !== undefined) {
      params.termId = selectedTermId.value;
    }
    const { data } = await apiClient.get<TeacherSectionItem[]>('/teacher/sections', { params });
    sections.value = data;

    if (data.length === 0) {
      selectedSectionId.value = null;
    } else if (!data.some((item) => item.id === selectedSectionId.value)) {
      selectedSectionId.value = data[0]?.id ?? null;
    }
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loadingSections.value = false;
  }
}

function statusLabel(status: TeacherSectionItem['status']): string {
  switch (status) {
    case 'DRAFT':
      return '草稿';
    case 'PUBLISHED':
      return '已发布';
    case 'CLOSED':
      return '选课已结束';
    case 'CANCELLED':
      return '已停开';
  }
}

function statusTagType(
  status: TeacherSectionItem['status'],
): 'info' | 'success' | 'warning' | 'danger' {
  switch (status) {
    case 'DRAFT':
      return 'info';
    case 'PUBLISHED':
      return 'success';
    case 'CLOSED':
      return 'warning';
    case 'CANCELLED':
      return 'danger';
  }
}

function timeKindLabel(kind: TeacherSectionItem['timeKind']): string {
  switch (kind) {
    case 'FIXED':
      return '固定时段';
    case 'FLEXIBLE':
      return '自由时间';
    case 'UNSCHEDULED':
      return '时间待确认';
  }
}

watch(
  () => route.path,
  (path) => {
    if (path.includes('syllabus')) {
      activeTab.value = 'content';
    } else if (path.includes('classes')) {
      activeTab.value = 'roster';
    }
  },
);

watch(selectedTermId, (id) => {
  if (id && id !== Number(route.query.termId))
    void router.replace({ query: { ...route.query, termId: id } });
  void loadSections();
});

function openTask(name: string | number) {
  if ((name === 'changes' || name === 'results') && selectedSection.value) {
    void router.push({
      path: '/' + name,
      query: { termId: selectedSection.value.termId, sectionId: selectedSection.value.id },
    });
    return false;
  }
  return true;
}

onMounted(async () => {
  await loadTerms();
  await loadSections();
});
</script>

<template>
  <div class="teacher-catalog-page">
    <section class="cms-panel">
      <div class="panel-header">
        <div>
          <h1 class="panel-title">教师教学工作区</h1>
          <p class="panel-subtitle">
            查看本人负责的教学班、按条件筛选本班学生名单，并维护教学大纲、考核构成与教学周历。
          </p>
        </div>

        <div class="header-controls">
          <el-select
            v-model="selectedTermId"
            placeholder="选择学期"
            :loading="loadingTerms"
            style="width: 220px"
          >
            <el-option
              v-for="term in terms"
              :key="term.id"
              :label="`${term.name}（${term.weekCount}周）`"
              :value="term.id"
            />
          </el-select>
          <el-button :loading="loadingSections" @click="loadSections">刷新班级</el-button>
        </div>
      </div>

      <div class="kpi-strip">
        <div class="kpi-card">
          <span class="kpi-label">本学期任课班数</span>
          <strong class="kpi-value cms-tabular">{{ sections.length }}</strong>
        </div>
        <div class="kpi-card">
          <span class="kpi-label">当前有效已选总人数</span>
          <strong class="kpi-value cms-tabular">{{ totalEnrolled }}</strong>
        </div>
        <div class="kpi-card">
          <span class="kpi-label">考核待发布班级</span>
          <strong class="kpi-value cms-tabular">{{ pendingAssessmentCount }}</strong>
        </div>
      </div>

      <el-alert
        v-if="errorMessage"
        type="error"
        show-icon
        :closable="false"
        :title="errorMessage"
        class="section-alert"
      />

      <el-table
        v-loading="loadingSections"
        :data="sections"
        border
        highlight-current-row
        row-key="id"
        :current-row-key="selectedSectionId ?? undefined"
        size="small"
        empty-text="当前学期暂无本人任课教学班"
        @current-change="(row: TeacherSectionItem | null) => (selectedSectionId = row?.id ?? null)"
      >
        <el-table-column label="课程" min-width="200">
          <template #default="{ row }">
            <div class="course-cell">
              <span class="cms-mono course-code">{{ row.courseCode }}</span>
              <strong>{{ row.courseName }}</strong>
              <span class="course-meta">
                {{ row.classCode }}班 · {{ row.credits }}学分 · {{ row.campus }}
              </span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="生效上课安排" min-width="240">
          <template #default="{ row }">
            <template v-if="row.timeKind === 'FIXED'">
              <div v-if="row.effectiveMeetings.length > 0" class="meeting-lines">
                <div
                  v-for="(m, idx) in row.effectiveMeetings"
                  :key="`${m.meetingId}-${idx}`"
                  class="meeting-line"
                >
                  {{ m.formatted }}
                </div>
              </div>
              <div v-else-if="row.meetings.length > 0" class="meeting-lines">
                <div v-for="m in row.meetings" :key="m.id" class="meeting-line">
                  {{ m.formatted }}
                </div>
              </div>
              <span v-else class="muted-text">未配置时段</span>
            </template>
            <el-tag v-else type="info" effect="plain" size="small">
              {{ timeKindLabel(row.timeKind) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="已选 / 容量" width="110" align="center">
          <template #default="{ row }">
            <span class="cms-tabular">{{ row.enrolledCount }} / {{ row.capacity }}</span>
          </template>
        </el-table-column>

        <el-table-column label="考核状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag
              :type="row.assessmentPending ? 'warning' : 'success'"
              size="small"
              effect="plain"
            >
              {{ row.assessmentPending ? '待发布' : '已填写' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="105" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <section v-if="selectedSection" class="cms-panel detail-panel">
      <div class="detail-header">
        <div>
          <h2 class="detail-title">
            <span class="cms-mono">{{ selectedSection.courseCode }}</span>
            {{ selectedSection.courseName }}（{{ selectedSection.classCode }}班）
          </h2>
          <p class="detail-subtitle">
            {{ selectedSection.termName }} · {{ selectedSection.department }} ·
            {{ selectedSection.category }} · {{ selectedSection.campus }}校区
          </p>
        </div>
        <el-tag :type="statusTagType(selectedSection.status)">
          {{ statusLabel(selectedSection.status) }}
        </el-tag>
      </div>

      <el-tabs v-model="activeTab" :before-leave="openTask">
        <el-tab-pane label="本班学生名单与筛选" name="roster">
          <CatalogRosterPanel
            :api-client="apiClient"
            :section-id="selectedSection.id"
            :capacity="selectedSection.capacity"
          />
        </el-tab-pane>
        <el-tab-pane label="教学大纲、考核与周历" name="content">
          <CatalogContentEditor
            :api-client="apiClient"
            :section="selectedSection"
            @saved="loadSections"
          />
        </el-tab-pane>
        <el-tab-pane label="教学变更" name="changes" />
        <el-tab-pane label="成绩录入" name="results" />
      </el-tabs>
    </section>

    <section v-else-if="!loadingSections" class="cms-panel">
      <el-empty description="请选择一个任课教学班查看学生名单或维护教学内容" />
    </section>
  </div>
</template>

<style scoped>
.teacher-catalog-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-width: 1280px;
}

.cms-panel {
  background-color: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 6px;
  padding: 20px;
}

.panel-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 16px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--cms-border-color);
}

.panel-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: var(--cms-text-primary);
}

.panel-subtitle {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--cms-text-secondary);
}

.header-controls {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.kpi-strip {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.kpi-card {
  padding: 12px 14px;
  background-color: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.kpi-label {
  font-size: 12px;
  color: var(--cms-text-secondary);
}

.kpi-value {
  font-size: 20px;
  font-weight: 600;
  color: var(--cms-primary);
}

.section-alert {
  margin-bottom: 12px;
}

.course-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.course-code {
  font-size: 12px;
  color: var(--cms-text-muted);
}

.course-meta {
  font-size: 12px;
  color: var(--cms-text-secondary);
}

.meeting-lines {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.meeting-line {
  font-size: 12px;
  color: var(--cms-text-primary);
}

.muted-text {
  color: var(--cms-text-muted);
  font-size: 12px;
}

.detail-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.detail-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--cms-text-primary);
}

.detail-subtitle {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--cms-text-secondary);
}
</style>
