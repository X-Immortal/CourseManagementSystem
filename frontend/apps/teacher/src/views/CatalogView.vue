<script setup lang="ts">
import { ElButton, ElInput, ElTable, ElTableColumn } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  catalogApi,
  statusText,
  timeText,
  type Status,
  type TimeKind,
} from '@cms/shared/teaching/catalog';
import { useTeachingQuery } from '@cms/shared/teaching/useTeaching';
import '@cms/shared/teaching/panel.css';
import TeacherSection from './TeacherSection.vue';
const { api, termId } = usePortal();
const catalog = catalogApi(api);
const {
  data: sections,
  error,
  loading,
  reload,
} = useTeachingQuery(termId, (term) => catalog.sections('teacher', term));
const query = ref('');
const selected = ref<number | null>(null);
const rows = computed(
  () =>
    sections.value?.filter((s) =>
      (s.code + s.name + s.classCode + s.campus).includes(query.value.trim()),
    ) ?? [],
);
watch(termId, () => {
  selected.value = null;
  query.value = '';
});
</script>
<template>
  <section class="teaching-panel">
    <div class="teaching-head"><h2>我的教学班</h2></div>
    <div class="teaching-card teaching-stack">
      <div class="teaching-field">
        <span>查找教学班</span>
        <el-input v-model="query" clearable placeholder="课号、课程名称、班号或校区" />
      </div>
      <div v-if="error" class="teaching-error" role="alert">
        {{ error }} <el-button @click="reload">重试</el-button>
      </div>
      <el-table
        v-else
        v-loading="loading"
        :data="rows"
        empty-text="当前条件下没有任课教学班"
        row-key="id"
      >
        <el-table-column label="教学班" min-width="180">
          <template #default="{ row }">
            <strong>{{ row.name }}</strong>
            <div class="teaching-caption">{{ row.code }} · {{ row.classCode }} 班</div>
          </template>
        </el-table-column>
        <el-table-column prop="campus" label="校区" min-width="110" />
        <el-table-column label="时间类型" min-width="110">
          <template #default="{ row }">{{ timeText[row.timeKind as TimeKind] }}</template>
        </el-table-column>
        <el-table-column label="在册人数" min-width="110">
          <template #default="{ row }">{{ row.enrolled }} / {{ row.capacity }}</template>
        </el-table-column>
        <el-table-column label="状态" min-width="90">
          <template #default="{ row }">{{ statusText[row.status as Status] }}</template>
        </el-table-column>
        <!-- @vue-generic {import('@cms/shared/teaching/catalog').Section} -->
        <el-table-column label="操作" min-width="140">
          <template #default="{ row }">
            <el-button link type="primary" @click="selected = row.id">教学内容与名单</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <TeacherSection
      v-if="selected"
      :id="selected"
      :key="selected"
      @close="selected = null"
      @saved="reload"
    />
  </section>
</template>
