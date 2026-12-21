<script setup lang="ts">
import {
  ElBacktop,
  ElButton,
  ElInput,
  ElOption,
  ElPagination,
  ElRadioButton,
  ElRadioGroup,
  ElSelect,
  ElTable,
  ElTableColumn,
} from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  catalogApi,
  statusText,
  timeText,
  type Section,
  type Status,
  type TimeKind,
} from '@cms/shared/teaching/catalog';
import { useTeachingQuery } from '@cms/shared/teaching/useTeaching';
import '@cms/shared/teaching/panel.css';
import CatalogDirectory from './CatalogDirectory.vue';
import SectionReview from './SectionReview.vue';

const { api, termId, terms } = usePortal();
const catalog = catalogApi(api);
const {
  data: sections,
  error,
  loading,
  reload,
} = useTeachingQuery(termId, (id) => catalog.sections('admin', id));
const tab = ref<'sections' | 'courses'>('sections');
const query = ref('');
const filter = ref('');
const page = ref(1);
const pageSize = ref(20);
const selected = ref<Section | null>(null);
const reviewOpen = ref(false);
const current = computed(() => terms.value.find((t) => t.id === termId.value));
const rows = computed(() => {
  const needle = query.value.trim().toLowerCase();
  return (
    sections.value?.filter(
      (s) =>
        (!filter.value || s.status === filter.value) &&
        (!needle ||
          (s.code + s.name + s.classCode + s.teacher + s.campus).toLowerCase().includes(needle)),
    ) ?? []
  );
});
const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize.value;
  return rows.value.slice(start, start + pageSize.value);
});
watch([query, filter, termId], () => {
  page.value = 1;
});
watch([termId, tab], () => {
  reviewOpen.value = false;
  selected.value = null;
});
function inspect(s: Section) {
  selected.value = s;
  reviewOpen.value = true;
}
function saved() {
  reviewOpen.value = false;
  void reload();
}
</script>
<template>
  <section class="teaching-panel catalog-page">
    <div class="teaching-head">
      <h2 style="margin: 0">课程与开课库</h2>
      <el-radio-group v-model="tab" aria-label="课程与开课库视图">
        <el-radio-button value="sections">教学班</el-radio-button>
        <el-radio-button value="courses">课程目录</el-radio-button>
      </el-radio-group>
    </div>
    <CatalogDirectory v-if="tab === 'courses'" />
    <div v-else class="teaching-card teaching-stack">
      <div class="teaching-head">
        <h3>{{ current?.name ?? '教学班' }}（共 {{ rows.length }} 个）</h3>
      </div>
      <div class="teaching-form">
        <div class="teaching-field">
          <span>搜索教学班</span>
          <el-input v-model="query" clearable placeholder="课号、课名、教师、校区或班号" />
        </div>
        <div class="teaching-field">
          <span>开课状态</span>
          <el-select v-model="filter" aria-label="开课状态" style="width: 100%">
            <el-option value="" label="全部状态" />
            <el-option
              v-for="(label, status) in statusText"
              :key="status"
              :value="status"
              :label="label"
            />
          </el-select>
        </div>
      </div>
      <div v-if="error" role="alert" class="teaching-error">
        {{ error }} <el-button @click="reload">重试</el-button>
      </div>
      <el-table
        v-else
        v-loading="loading"
        :data="pagedRows"
        empty-text="没有符合条件的教学班"
        row-key="id"
      >
        <el-table-column label="教学班" min-width="180">
          <template #default="{ row }">
            <strong>{{ row.name }}</strong>
            <div class="teaching-caption">{{ row.code }} · {{ row.classCode }} 班</div>
          </template>
        </el-table-column>
        <el-table-column label="教师与校区" min-width="150">
          <template #default="{ row }">{{ row.teacher }} · {{ row.campus }}</template>
        </el-table-column>
        <el-table-column label="时间类型" min-width="110">
          <template #default="{ row }">{{ timeText[row.timeKind as TimeKind] }}</template>
        </el-table-column>
        <el-table-column label="人数 / 容量" min-width="110">
          <template #default="{ row }">{{ row.enrolled }} / {{ row.capacity }}</template>
        </el-table-column>
        <el-table-column label="状态" min-width="90">
          <template #default="{ row }">{{ statusText[row.status as Status] }}</template>
        </el-table-column>
        <!-- @vue-generic {import('@cms/shared/teaching/catalog').Section} -->
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-button link type="primary" @click="inspect(row)">查看详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!error && rows.length > 0" style="display: flex; justify-content: flex-end">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="[20, 50, 100]"
          :total="rows.length"
          layout="total, sizes, prev, pager, next"
        />
      </div>
    </div>
    <SectionReview
      v-if="reviewOpen && selected"
      :section="selected"
      mode="preview"
      @saved="saved"
      @close="reviewOpen = false"
    />
    <el-backtop :right="48" :bottom="56" :visibility-height="220" aria-label="回到顶部">
      <svg
        viewBox="0 0 24 24"
        width="18"
        height="18"
        fill="none"
        stroke="currentColor"
        stroke-width="2.2"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
      >
        <path d="M12 19V5" />
        <path d="M5 12l7-7 7 7" />
      </svg>
    </el-backtop>
  </section>
</template>
<style scoped>
.catalog-page {
  max-width: 1200px;
  margin: 0 auto;
}
</style>
