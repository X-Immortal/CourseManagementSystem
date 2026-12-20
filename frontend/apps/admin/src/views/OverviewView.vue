<script setup lang="ts">
import { ElAlert, ElButton, ElCard, ElEmpty, ElSkeleton, ElTag } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { apiErrorMessage, usePortal } from '@cms/shared';

interface OverviewStats {
  studentCount: number;
  adminCount: number;
  activeAccountCount: number;
  disabledAccountCount: number;
  termCount: number;
  courseCount: number;
  programVersionCount: number;
  courseGroupCount: number;
  confirmedResultCount: number;
  termSectionCount: number;
  publishedSectionCount: number;
  termEnrollmentCount: number;
}

interface RecentActivity {
  id: number;
  occurredAt: string;
  action: string;
  actorName: string;
  studentName: string | null;
  courseCode: string | null;
  courseName: string | null;
  classCode: string | null;
  detail: string;
}

interface AdminOverviewResponse {
  stats: OverviewStats;
  recentActivities: RecentActivity[];
}

const ACTION_LABELS: Record<string, string> = {
  ENROLL: '正式选课',
  DROP: '正式退课',
  ADMIN_CANCEL_SECTION_DROP: '停开撤销选课',
  CREATE_TERM: '新增学期',
  UPDATE_TERM: '调整学期轮次',
  CREATE_COURSE: '新增课程',
  UPDATE_COURSE: '修改课程',
  CREATE_SECTION: '新建教学班',
  UPDATE_SECTION: '修改开课设置',
  PUBLISH_SECTION: '发布开课',
  CLOSE_SECTION: '结束选课',
  CANCEL_SECTION: '停开教学班',
  PUBLISH_PROGRAM: '发布培养方案',
  BIND_PROGRAM: '绑定培养方案',
  CONFIRM_RESULT: '确认修读成绩',
  REGISTER_RESULT: '登记修读成绩',
  CORRECT_RESULT: '更正修读成绩',
  REGISTER_ACCOUNT: '学生注册账号',
  UPDATE_PROFILE: '更新个人资料',
  CHANGE_EMAIL: '更换绑定邮箱',
  CHANGE_PASSWORD: '修改登录密码',
  RESET_PASSWORD_BY_EMAIL: '邮箱重置密码',
  REVOKE_SESSIONS: '注销其他会话',
  ADMIN_CREATE_ACCOUNT: '新建账号',
  ADMIN_UPDATE_ACCOUNT: '编辑账号',
  ADMIN_RESET_PASSWORD: '重置账号密码',
  ADMIN_TOGGLE_ACCOUNT_STATUS: '变更账号状态',
};

const { api, termId, terms } = usePortal();
const router = useRouter();

const loading = ref(false);
const errorMessage = ref('');
const overview = ref<AdminOverviewResponse | null>(null);

const currentTermName = computed(
  () => terms.value.find((t) => t.id === termId.value)?.name ?? '全部学期',
);

function actionLabel(action: string): string {
  return ACTION_LABELS[action] ?? action;
}

function formatTime(iso: string): string {
  const date = new Date(iso);
  return Number.isNaN(date.getTime())
    ? iso
    : date.toLocaleString('zh-CN', {
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
        hour12: false,
      });
}

function go(path: string) {
  void router.push({ path, query: termId.value ? { termId: termId.value } : {} });
}

async function loadOverview(): Promise<void> {
  loading.value = true;
  errorMessage.value = '';
  try {
    const params = termId.value ? { termId: termId.value } : {};
    const { data } = await api.get<AdminOverviewResponse>('/admin/overview', { params });
    overview.value = data;
  } catch (error) {
    errorMessage.value = apiErrorMessage(error);
  } finally {
    loading.value = false;
  }
}

watch(
  termId,
  () => {
    void loadOverview();
  },
  { immediate: true },
);
</script>

<template>
  <section class="overview-page">
    <header class="page-head">
      <div>
        <h1>系统概览</h1>
        <p>
          当前统计学期：<strong>{{ currentTermName }}</strong> ·
          聚焦平台账号运行状态、课程与培养方案数据维护及近期审计动态。
        </p>
      </div>
      <el-button :loading="loading" @click="loadOverview">刷新数据</el-button>
    </header>

    <el-alert v-if="errorMessage" :title="errorMessage" type="error" show-icon :closable="false" />

    <el-skeleton v-if="loading && !overview" :rows="6" animated />

    <template v-else-if="overview">
      <div class="stat-grid">
        <article class="stat-card" @click="go('/accounts')">
          <div class="stat-top">
            <span class="stat-label">学生账号</span>
            <span class="stat-badge tone-blue" aria-hidden="true">账</span>
          </div>
          <div class="stat-value">{{ overview.stats.studentCount }}</div>
          <div class="stat-meta">
            活跃 {{ overview.stats.activeAccountCount }} · 管理员 {{ overview.stats.adminCount }}
            <span v-if="overview.stats.disabledAccountCount">
              · 停用 {{ overview.stats.disabledAccountCount }}
            </span>
          </div>
        </article>

        <article class="stat-card" @click="go('/offerings')">
          <div class="stat-top">
            <span class="stat-label">本学期教学班</span>
            <span class="stat-badge tone-teal" aria-hidden="true">课</span>
          </div>
          <div class="stat-value">{{ overview.stats.termSectionCount }}</div>
          <div class="stat-meta">
            已发布 {{ overview.stats.publishedSectionCount }} · 课程目录
            {{ overview.stats.courseCount }} 门
          </div>
        </article>

        <article class="stat-card" @click="go('/offerings')">
          <div class="stat-top">
            <span class="stat-label">本学期有效选课</span>
            <span class="stat-badge tone-indigo" aria-hidden="true">选</span>
          </div>
          <div class="stat-value">{{ overview.stats.termEnrollmentCount }}</div>
          <div class="stat-meta">覆盖 {{ overview.stats.termCount }} 个学期 · 学生端实时同步</div>
        </article>

        <article class="stat-card" @click="go('/programs')">
          <div class="stat-top">
            <span class="stat-label">培养方案版本</span>
            <span class="stat-badge tone-amber" aria-hidden="true">案</span>
          </div>
          <div class="stat-value">{{ overview.stats.programVersionCount }}</div>
          <div class="stat-meta">
            共享课程包 {{ overview.stats.courseGroupCount }} 组 · 支持南大教务批量同步
          </div>
        </article>
      </div>

      <div class="overview-columns">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="card-head">
              <strong>常用管理入口</strong>
              <span class="card-sub">维护学生端所需基础数据与平台账号</span>
            </div>
          </template>
          <div class="shortcut-list">
            <button type="button" class="shortcut-item" @click="go('/accounts')">
              <div>
                <strong>账号管理</strong>
                <p>检索、创建与编辑学生及系统管理员账号，支持启停与重置密码。</p>
              </div>
              <span class="shortcut-arrow" aria-hidden="true">→</span>
            </button>
            <button type="button" class="shortcut-item" @click="go('/offerings')">
              <div>
                <strong>课程与开课库</strong>
                <p>只读核查已同步的校方课程目录、当前学期教学班安排与学期配置。</p>
              </div>
              <span class="shortcut-arrow" aria-hidden="true">→</span>
            </button>
            <button type="button" class="shortcut-item" @click="go('/programs')">
              <div>
                <strong>培养方案库</strong>
                <p>同步近 4 年本科主修培养方案，查看与导入结构化课程要求树。</p>
              </div>
              <span class="shortcut-arrow" aria-hidden="true">→</span>
            </button>
            <button type="button" class="shortcut-item" @click="go('/activity')">
              <div>
                <strong>操作日志</strong>
                <p>按操作类型与关键词检索选退课、数据变更与账号治理审计记录。</p>
              </div>
              <span class="shortcut-arrow" aria-hidden="true">→</span>
            </button>
          </div>
        </el-card>

        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="card-head">
              <strong>近期操作动态</strong>
              <el-button link type="primary" @click="go('/activity')">查看全部日志 →</el-button>
            </div>
          </template>
          <el-empty
            v-if="!overview.recentActivities.length"
            description="暂无系统操作记录"
            :image-size="64"
          />
          <ul v-else class="activity-feed">
            <li v-for="entry in overview.recentActivities" :key="entry.id" class="activity-row">
              <div class="activity-main">
                <el-tag size="small" effect="plain">{{ actionLabel(entry.action) }}</el-tag>
                <span class="activity-actor">{{ entry.actorName }}</span>
                <span v-if="entry.courseName" class="activity-course">
                  {{ entry.courseName
                  }}<template v-if="entry.classCode"> · {{ entry.classCode }} 班</template>
                </span>
              </div>
              <p v-if="entry.detail" class="activity-detail">{{ entry.detail }}</p>
              <time class="activity-time">{{ formatTime(entry.occurredAt) }}</time>
            </li>
          </ul>
        </el-card>
      </div>
    </template>
  </section>
</template>

<style scoped>
.overview-page {
  max-width: 1200px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 16px;
  flex-wrap: wrap;
}

.page-head h1 {
  margin: 0 0 6px;
  font-size: 24px;
}

.page-head p {
  margin: 0;
  color: var(--cms-muted, #5c6574);
  font-size: 14px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.stat-card {
  background: var(--cms-surface, #fff);
  border: 1px solid var(--cms-border, #e2e8f0);
  border-radius: 12px;
  padding: 18px 20px;
  cursor: pointer;
  transition:
    border-color 0.16s ease,
    box-shadow 0.16s ease,
    transform 0.16s ease;
}

.stat-card:hover {
  border-color: var(--el-color-primary-light-5, #a0cfff);
  box-shadow: 0 6px 18px rgba(15, 23, 42, 0.06);
  transform: translateY(-1px);
}

.stat-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}

.stat-label {
  font-size: 13px;
  color: var(--cms-muted, #64748b);
  font-weight: 500;
}

.stat-badge {
  width: 28px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 700;
  border-radius: 8px;
}

.shortcut-arrow {
  font-size: 16px;
  color: var(--cms-muted, #64748b);
  flex-shrink: 0;
}

.tone-blue {
  color: #2563eb;
  background: #eff6ff;
}

.tone-teal {
  color: #0d9488;
  background: #f0fdfa;
}

.tone-indigo {
  color: #4f46e5;
  background: #eef2ff;
}

.tone-amber {
  color: #d97706;
  background: #fffbeb;
}

.stat-value {
  font-size: 30px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--cms-text, #0f172a);
}

.stat-meta {
  margin-top: 8px;
  font-size: 12px;
  color: var(--cms-muted, #64748b);
}

.overview-columns {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.card-sub {
  font-size: 12px;
  color: var(--cms-muted, #64748b);
}

.shortcut-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.shortcut-item {
  width: 100%;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  text-align: left;
  background: var(--cms-surface-subtle, #f8fafc);
  border: 1px solid var(--cms-border, #e2e8f0);
  border-radius: 10px;
  padding: 14px 16px;
  cursor: pointer;
  color: inherit;
  font: inherit;
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease;
}

.shortcut-item:hover {
  border-color: var(--el-color-primary-light-5, #a0cfff);
  background: #f1f5f9;
}

.shortcut-item strong {
  display: block;
  font-size: 15px;
  margin-bottom: 4px;
}

.shortcut-item p {
  margin: 0;
  font-size: 13px;
  color: var(--cms-muted, #64748b);
}

.activity-feed {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}

.activity-row {
  padding: 10px 0;
  border-bottom: 1px solid var(--cms-border, #e2e8f0);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.activity-row:last-child {
  border-bottom: none;
  padding-bottom: 0;
}

.activity-row:first-child {
  padding-top: 0;
}

.activity-main {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 13px;
}

.activity-actor {
  font-weight: 600;
}

.activity-course {
  color: var(--cms-muted, #475569);
}

.activity-detail {
  margin: 0;
  font-size: 12px;
  color: var(--cms-muted, #64748b);
  word-break: break-word;
}

.activity-time {
  font-size: 11px;
  color: #94a3b8;
}

@media (max-width: 960px) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .overview-columns {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .stat-grid {
    grid-template-columns: 1fr;
  }
}
</style>
