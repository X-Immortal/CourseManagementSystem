<script setup lang="ts">
import { ref, watch } from 'vue';
import type { AxiosInstance } from 'axios';
import { toApiClientError } from '@cms/shared';

export interface RosterStudentItem {
  studentId: number;
  username: string;
  displayName: string;
  major: string | null;
  entryYear: number | null;
  source: 'SELF' | 'ASSIGNED';
  updatedAt: string;
}

export interface RosterResponse {
  sectionId: number;
  totalActive: number;
  assignedCount: number;
  selfCount: number;
  availableMajors: string[];
  availableEntryYears: number[];
  students: RosterStudentItem[];
}

const props = defineProps<{
  apiClient: AxiosInstance;
  sectionId: number;
  capacity: number;
}>();

const loading = ref(false);
const errorMessage = ref<string | null>(null);
const roster = ref<RosterResponse | null>(null);

const keyword = ref('');
const source = ref<'' | 'SELF' | 'ASSIGNED'>('');
const major = ref('');
const entryYear = ref<number | undefined>(undefined);

async function loadRoster(): Promise<void> {
  loading.value = true;
  errorMessage.value = null;
  try {
    const params: Record<string, string | number> = {};
    if (keyword.value.trim()) params.keyword = keyword.value.trim();
    if (source.value) params.source = source.value;
    if (major.value) params.major = major.value;
    if (entryYear.value !== undefined) params.entryYear = entryYear.value;

    const { data } = await props.apiClient.get<RosterResponse>(
      `/teacher/sections/${props.sectionId}/roster`,
      { params },
    );
    roster.value = data;
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loading.value = false;
  }
}

function resetFilters(): void {
  keyword.value = '';
  source.value = '';
  major.value = '';
  entryYear.value = undefined;
  void loadRoster();
}

function formatDateTime(value: string | null | undefined): string {
  if (!value) return '-';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString('zh-CN', { hour12: false });
}

watch(
  () => props.sectionId,
  () => {
    keyword.value = '';
    source.value = '';
    major.value = '';
    entryYear.value = undefined;
    void loadRoster();
  },
  { immediate: true },
);
</script>

<template>
  <div class="roster-panel">
    <div class="roster-summary-bar">
      <div class="roster-stats">
        <el-tag type="primary" effect="plain">
          有效已选：<strong class="cms-tabular">{{ roster?.totalActive ?? 0 }}</strong> /
          {{ props.capacity }}
        </el-tag>
        <el-tag type="warning" effect="plain">
          指选：<strong class="cms-tabular">{{ roster?.assignedCount ?? 0 }}</strong>
        </el-tag>
        <el-tag type="success" effect="plain">
          自选：<strong class="cms-tabular">{{ roster?.selfCount ?? 0 }}</strong>
        </el-tag>
      </div>
      <el-button size="small" :loading="loading" @click="loadRoster">刷新名单</el-button>
    </div>

    <div class="roster-filters">
      <el-input
        v-model="keyword"
        placeholder="搜索学号或姓名"
        clearable
        style="width: 200px"
        @keyup.enter="loadRoster"
        @clear="loadRoster"
      />
      <el-select
        v-model="source"
        placeholder="选课来源"
        clearable
        style="width: 130px"
        @change="loadRoster"
      >
        <el-option label="指选" value="ASSIGNED" />
        <el-option label="自选" value="SELF" />
      </el-select>
      <el-select
        v-model="major"
        placeholder="专业筛选"
        clearable
        style="width: 160px"
        @change="loadRoster"
      >
        <el-option
          v-for="item in roster?.availableMajors ?? []"
          :key="item"
          :label="item"
          :value="item"
        />
      </el-select>
      <el-select
        v-model="entryYear"
        placeholder="年级筛选"
        clearable
        style="width: 120px"
        @change="loadRoster"
      >
        <el-option
          v-for="yr in roster?.availableEntryYears ?? []"
          :key="yr"
          :label="`${yr} 级`"
          :value="yr"
        />
      </el-select>
      <el-button type="primary" size="small" :loading="loading" @click="loadRoster">
        筛选
      </el-button>
      <el-button size="small" @click="resetFilters">重置</el-button>
    </div>

    <el-alert
      v-if="errorMessage"
      type="error"
      show-icon
      :closable="false"
      :title="errorMessage"
      class="roster-alert"
    />

    <el-table
      v-loading="loading"
      :data="roster?.students ?? []"
      border
      stripe
      size="small"
      empty-text="当前筛选条件下暂无已选学生"
    >
      <el-table-column prop="username" label="学号 / 账号" min-width="130">
        <template #default="{ row }">
          <span class="cms-mono">{{ row.username }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="displayName" label="姓名" min-width="110" />
      <el-table-column prop="major" label="专业" min-width="140">
        <template #default="{ row }">
          {{ row.major || '-' }}
        </template>
      </el-table-column>
      <el-table-column prop="entryYear" label="年级" width="90">
        <template #default="{ row }">
          <span class="cms-tabular">{{ row.entryYear ? `${row.entryYear} 级` : '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="source" label="选课来源" width="110">
        <template #default="{ row }">
          <el-tag :type="row.source === 'ASSIGNED' ? 'warning' : 'success'" size="small">
            {{ row.source === 'ASSIGNED' ? '指选（禁退）' : '自选' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="updatedAt" label="更新时间" min-width="165">
        <template #default="{ row }">
          <span class="cms-tabular">{{ formatDateTime(row.updatedAt) }}</span>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<style scoped>
.roster-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.roster-summary-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.roster-stats {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.roster-filters {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.roster-alert {
  margin-bottom: 4px;
}
</style>
