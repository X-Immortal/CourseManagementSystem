<script setup lang="ts">
import { onMounted, ref } from 'vue';
import type { AxiosInstance } from 'axios';
import { toApiClientError } from '@cms/shared';

interface ActivityItem {
  id: number;
  actorId: number;
  actorName: string;
  actorRole: string;
  action: string;
  sectionId: number | null;
  sectionLabel: string | null;
  subjectId: number | null;
  subjectName: string | null;
  detail: string;
  occurredAt: string;
}

const props = defineProps<{
  apiClient: AxiosInstance;
}>();

const loading = ref(false);
const errorMessage = ref<string | null>(null);
const items = ref<ActivityItem[]>([]);

async function loadActivities(): Promise<void> {
  loading.value = true;
  errorMessage.value = null;
  try {
    const { data } = await props.apiClient.get<ActivityItem[]>('/admin/activities', {
      params: { limit: 80 },
    });
    items.value = data;
  } catch (error) {
    errorMessage.value = toApiClientError(error).message;
  } finally {
    loading.value = false;
  }
}

function formatDateTime(value: string): string {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false });
}

onMounted(() => {
  void loadActivities();
});

defineExpose({ reload: loadActivities });
</script>

<template>
  <div class="activity-panel">
    <div class="toolbar">
      <span class="hint-text"
        >展示最近的课程目录维护、轮次规则变更、开课发布、结束选课及停开退选审计日志。</span
      >
      <el-button size="small" :loading="loading" @click="loadActivities">刷新日志</el-button>
    </div>

    <el-alert v-if="errorMessage" type="error" show-icon :closable="false" :title="errorMessage" />

    <el-table
      v-loading="loading"
      :data="items"
      border
      stripe
      size="small"
      empty-text="暂无业务操作日志"
    >
      <el-table-column prop="occurredAt" label="时间" width="170">
        <template #default="{ row }">
          <span class="cms-tabular">{{ formatDateTime(row.occurredAt) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作人" width="120">
        <template #default="{ row }">
          <span>{{ row.actorName }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="action" label="动作类型" width="205">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.action }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="关联教学班" min-width="190">
        <template #default="{ row }">
          {{ row.sectionLabel || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="受影响对象" width="110">
        <template #default="{ row }">
          {{ row.subjectName || '-' }}
        </template>
      </el-table-column>
      <el-table-column prop="detail" label="日志详情" min-width="260" />
    </el-table>
  </div>
</template>

<style scoped>
.activity-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.hint-text {
  font-size: 13px;
  color: var(--cms-text-secondary);
}
</style>
