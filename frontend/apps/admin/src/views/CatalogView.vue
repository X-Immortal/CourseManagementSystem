<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { toApiClientError, type PortalAuthModule } from '@cms/shared';
import { adminAuthModule } from '../router';
import CatalogActivityPanel from './CatalogActivityPanel.vue';
import CatalogCoursesPanel, { type AdminCourseItem } from './CatalogCoursesPanel.vue';
import CatalogImpactDialog from './CatalogImpactDialog.vue';
import CatalogPublishPreviewDialog from './CatalogPublishPreviewDialog.vue';
import CatalogSectionEditorDialog, {
  type EditableSection,
  type TeacherOption,
} from './CatalogSectionEditorDialog.vue';
import CatalogTermsPanel from './CatalogTermsPanel.vue';

interface TermSummary {
  id: number;
  name: string;
  weekCount: number;
  startsOn: string;
  enrollmentOpens: string;
  enrollmentCloses: string;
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

interface AdminSectionItem extends EditableSection {
  courseCode: string;
  courseName: string;
  credits: number;
  department: string;
  category: string;
  termName: string;
  teacherUsername: string;
  teacherName: string;
  assessmentPending: boolean;
  effectiveMeetings: EffectiveMeetingSummary[];
}

const props = defineProps<{
  authModule?: PortalAuthModule;
}>();

const activeAuthModule = props.authModule ?? adminAuthModule;
const apiClient = activeAuthModule.apiClient;
const route = useRoute();
const router = useRouter();

function resolveInitialTab(path: string): 'sections' | 'courses' | 'terms' | 'activities' {
  if (path.includes('catalog')) return 'courses';
  if (path.includes('rounds')) return 'terms';
  return 'sections';
}

const activeTab = ref<'sections' | 'courses' | 'terms' | 'activities'>(
  resolveInitialTab(route.path),
);

const terms = ref<TermSummary[]>([]);
const selectedTermId = ref<number | undefined>(Number(route.query.termId) || undefined);
const courses = ref<AdminCourseItem[]>([]);
const teachers = ref<TeacherOption[]>([]);
const sections = ref<AdminSectionItem[]>([]);

const statusFilter = ref<'' | 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'CANCELLED'>('');
const keywordFilter = ref('');

const loadingSections = ref(false);
const errorMessage = ref<string | null>(null);

const editorVisible = ref(false);
const editingSection = ref<EditableSection | null>(null);

const previewVisible = ref(false);
const previewSectionId = ref<number | null>(null);

const impactVisible = ref(false);
const impactMode = ref<'close' | 'cancel'>('close');
const impactSectionId = ref<number | null>(null);

const activityPanelRef = ref<InstanceType<typeof CatalogActivityPanel> | null>(null);

const currentTerm = computed(() => terms.value.find((t) => t.id === selectedTermId.value) ?? null);

const currentRoundBadge = computed(() => {
  const term = currentTerm.value;
  if (!term) return null;
  const now = Date.now();
  const opens = Date.parse(term.enrollmentOpens);
  const closes = Date.parse(term.enrollmentCloses);
  if (now < opens) return { label: '轮次未开始', type: 'info' as const };
  if (now > closes) return { label: '轮次已结束', type: 'warning' as const };
  return { label: '选课开放中', type: 'success' as const };
});

async function loadReferenceData(): Promise<void> {
  try {
    const [termRes, courseRes, teacherRes] = await Promise.all([
      apiClient.get<TermSummary[]>('/terms'),
      apiClient.get<AdminCourseItem[]>('/admin/courses'),
      apiClient.get<TeacherOption[]>('/admin/teachers'),
    ]);
    terms.value = termRes.data;
    courses.value = courseRes.data;
    teachers.value = teacherRes.data;
    if (terms.value.length > 0 && selectedTermId.value === undefined) {
      selectedTermId.value = terms.value[0]?.id;
    }
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  }
}

async function loadSections(): Promise<void> {
  loadingSections.value = true;
  errorMessage.value = null;
  try {
    const params: Record<string, string | number> = {};
    if (selectedTermId.value !== undefined) params.termId = selectedTermId.value;
    if (statusFilter.value) params.status = statusFilter.value;
    if (keywordFilter.value.trim()) params.keyword = keywordFilter.value.trim();

    const { data } = await apiClient.get<AdminSectionItem[]>('/admin/sections', { params });
    sections.value = data;
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loadingSections.value = false;
  }
}

function openCreateSection(): void {
  editingSection.value = null;
  editorVisible.value = true;
}

function openEditSection(row: AdminSectionItem): void {
  editingSection.value = row;
  editorVisible.value = true;
}

function openPublishPreview(row: AdminSectionItem): void {
  previewSectionId.value = row.id;
  previewVisible.value = true;
}

function openImpactDialog(row: AdminSectionItem, mode: 'close' | 'cancel'): void {
  impactSectionId.value = row.id;
  impactMode.value = mode;
  impactVisible.value = true;
}

async function handleSectionMutated(): Promise<void> {
  await loadSections();
  activityPanelRef.value?.reload();
}

async function handleReferenceChanged(): Promise<void> {
  await loadReferenceData();
  await loadSections();
  activityPanelRef.value?.reload();
}

function statusLabel(status: AdminSectionItem['status']): string {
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
  status: AdminSectionItem['status'],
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

function formatEligibility(row: AdminSectionItem): string {
  if (row.requiredMajor && row.requiredYear) {
    return `${row.requiredMajor} · ${row.requiredYear}级`;
  }
  if (row.requiredMajor) return `限 ${row.requiredMajor}`;
  if (row.requiredYear) return `限 ${row.requiredYear}级`;
  return '不限';
}

function formatShortDate(value: string | null): string {
  if (!value) return '沿用学期';
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false });
}

watch(
  () => route.path,
  (path) => {
    activeTab.value = resolveInitialTab(path);
  },
);

watch(selectedTermId, (id) => {
  if (id && id !== Number(route.query.termId))
    void router.replace({ query: { ...route.query, termId: id } });
  void loadSections();
});

onMounted(async () => {
  await loadReferenceData();
  await loadSections();
});
</script>

<template>
  <div class="admin-catalog-page">
    <section class="cms-panel">
      <div class="panel-header">
        <div>
          <h1 class="panel-title">开课目录与发布管理</h1>
          <p class="panel-subtitle">
            维护课程目录、学期选退轮次、教学班多段安排、发布前冲突核查与学生视角预览，以及结束选课/停开影响确认。
          </p>
        </div>

        <div class="header-controls">
          <el-select v-model="selectedTermId" placeholder="选择当前学期" style="width: 220px">
            <el-option
              v-for="term in terms"
              :key="term.id"
              :label="`${term.name}（${term.weekCount}周）`"
              :value="term.id"
            />
          </el-select>

          <el-tag v-if="currentRoundBadge" :type="currentRoundBadge.type" effect="light">
            {{ currentRoundBadge.label }}
          </el-tag>
        </div>
      </div>

      <el-tabs v-model="activeTab">
        <el-tab-pane label="教学班与开课发布" name="sections">
          <div class="sections-toolbar">
            <div class="sections-filters">
              <el-input
                v-model="keywordFilter"
                placeholder="搜索课号、课名、班号、教师或校区"
                clearable
                style="width: 260px"
                @keyup.enter="loadSections"
                @clear="loadSections"
              />
              <el-select
                v-model="statusFilter"
                placeholder="教学班状态"
                clearable
                style="width: 140px"
                @change="loadSections"
              >
                <el-option label="草稿" value="DRAFT" />
                <el-option label="已发布" value="PUBLISHED" />
                <el-option label="选课已结束" value="CLOSED" />
                <el-option label="已停开" value="CANCELLED" />
              </el-select>
              <el-button :loading="loadingSections" @click="loadSections">查询</el-button>
            </div>

            <el-button type="primary" :disabled="!selectedTermId" @click="openCreateSection">
              新建教学班
            </el-button>
          </div>

          <el-alert
            v-if="errorMessage"
            type="error"
            show-icon
            :closable="false"
            :title="errorMessage"
            class="panel-alert"
          />

          <el-table
            v-loading="loadingSections"
            :data="sections"
            border
            stripe
            size="small"
            empty-text="当前学期暂无匹配的教学班"
          >
            <el-table-column label="课程与班号" min-width="200">
              <template #default="{ row }">
                <div class="cell-stack">
                  <span class="cms-mono cell-sub">{{ row.courseCode }}</span>
                  <strong>{{ row.courseName }}（{{ row.classCode }}班）</strong>
                  <span class="cell-sub">{{ row.credits }}学分 · {{ row.department }}</span>
                </div>
              </template>
            </el-table-column>

            <el-table-column label="教师 / 校区" width="130">
              <template #default="{ row }">
                <div class="cell-stack">
                  <span>{{ row.teacherName }}</span>
                  <span class="cell-sub">{{ row.campus }}校区</span>
                </div>
              </template>
            </el-table-column>

            <el-table-column label="多段安排" min-width="230">
              <template #default="{ row }">
                <template v-if="row.timeKind === 'FIXED'">
                  <div v-if="row.meetings.length > 0" class="cell-stack">
                    <span v-for="m in row.meetings" :key="m.id ?? m.formatted" class="meeting-item">
                      {{ m.formatted }}
                    </span>
                  </div>
                  <span v-else class="cell-sub">未配置时段</span>
                </template>
                <el-tag v-else type="info" size="small" effect="plain">
                  {{ row.timeKind === 'FLEXIBLE' ? '自由时间' : '时间待确认' }}
                </el-tag>
              </template>
            </el-table-column>

            <el-table-column label="人数 / 资格" width="135">
              <template #default="{ row }">
                <div class="cell-stack">
                  <span class="cms-tabular">{{ row.enrolledCount }} / {{ row.capacity }}</span>
                  <span class="cell-sub">{{ formatEligibility(row) }}</span>
                </div>
              </template>
            </el-table-column>

            <el-table-column label="逐班期限" min-width="175">
              <template #default="{ row }">
                <div class="cell-stack cell-sub">
                  <span>补选：{{ formatShortDate(row.addDeadline) }}</span>
                  <span>退选：{{ formatShortDate(row.dropDeadline) }}</span>
                </div>
              </template>
            </el-table-column>

            <el-table-column label="状态" width="105" align="center">
              <template #default="{ row }">
                <el-tag :type="statusTagType(row.status)" size="small">
                  {{ statusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>

            <el-table-column label="操作" width="235" fixed="right">
              <template #default="{ row }">
                <div class="row-actions">
                  <el-button
                    v-if="row.status !== 'CANCELLED'"
                    type="primary"
                    link
                    size="small"
                    @click="openEditSection(row)"
                  >
                    编辑
                  </el-button>
                  <el-button
                    v-if="row.status === 'DRAFT'"
                    type="success"
                    link
                    size="small"
                    @click="openPublishPreview(row)"
                  >
                    核查并发布
                  </el-button>
                  <el-button
                    v-if="row.status === 'PUBLISHED'"
                    type="warning"
                    link
                    size="small"
                    @click="openImpactDialog(row, 'close')"
                  >
                    结束选课
                  </el-button>
                  <el-button
                    v-if="row.status !== 'CANCELLED'"
                    type="danger"
                    link
                    size="small"
                    @click="openImpactDialog(row, 'cancel')"
                  >
                    停开
                  </el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="课程目录维护" name="courses">
          <CatalogCoursesPanel :api-client="apiClient" @changed="handleReferenceChanged" />
        </el-tab-pane>

        <el-tab-pane label="学期与选退轮次" name="terms">
          <CatalogTermsPanel :api-client="apiClient" @changed="handleReferenceChanged" />
        </el-tab-pane>

        <el-tab-pane label="发布与变更日志" name="activities">
          <CatalogActivityPanel ref="activityPanelRef" :api-client="apiClient" />
        </el-tab-pane>
      </el-tabs>
    </section>

    <CatalogSectionEditorDialog
      v-if="selectedTermId !== undefined"
      v-model:visible="editorVisible"
      :api-client="apiClient"
      :term-id="selectedTermId"
      :term-week-count="currentTerm?.weekCount ?? 18"
      :courses="courses"
      :teachers="teachers"
      :section="editingSection"
      @saved="handleSectionMutated"
    />

    <CatalogPublishPreviewDialog
      v-model:visible="previewVisible"
      :api-client="apiClient"
      :section-id="previewSectionId"
      @published="handleSectionMutated"
    />

    <CatalogImpactDialog
      v-model:visible="impactVisible"
      :mode="impactMode"
      :api-client="apiClient"
      :section-id="impactSectionId"
      @completed="handleSectionMutated"
    />
  </div>
</template>

<style scoped>
.admin-catalog-page {
  max-width: 1360px;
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
  margin-bottom: 14px;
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

.sections-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.sections-filters {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.panel-alert {
  margin-bottom: 12px;
}

.cell-stack {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cell-sub {
  font-size: 12px;
  color: var(--cms-text-secondary);
}

.meeting-item {
  font-size: 12px;
}

.row-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}
</style>
