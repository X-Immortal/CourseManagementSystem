<script setup lang="ts">
import {
  ElButton,
  ElInput,
  ElOption,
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
import SectionEditor from './SectionEditor.vue';
import SectionReview from './SectionReview.vue';

const { api, termId, terms } = usePortal();
const catalog = catalogApi(api);
const {
  data: sections,
  error,
  loading,
  reload,
} = useTeachingQuery(termId, (id) => catalog.sections('admin', id));
const tab = ref<'sections' | 'courses' | 'terms'>('sections');
const query = ref('');
const filter = ref('');
const editor = ref(false);
const selected = ref<Section | null>(null);
const review = ref<'preview' | 'close' | 'cancel' | null>(null);
const current = computed(() => terms.value.find((t) => t.id === termId.value));
const rows = computed(
  () =>
    sections.value?.filter(
      (s) =>
        (!filter.value || s.status === filter.value) &&
        (s.code + s.name + s.classCode + s.teacher + s.campus).includes(query.value.trim()),
    ) ?? [],
);
watch([termId, tab], () => {
  editor.value = false;
  review.value = null;
  selected.value = null;
});
function edit(s: Section | null) {
  selected.value = s;
  editor.value = true;
}
function inspect(s: Section, mode: 'preview' | 'close' | 'cancel') {
  selected.value = s;
  review.value = mode;
}
function saved() {
  editor.value = false;
  review.value = null;
  void reload();
}
</script>
<template>
  <section class="teaching-panel">
    <div class="teaching-head">
      <h2>开课管理</h2>
      <el-radio-group v-model="tab" aria-label="开课管理视图">
        <el-radio-button value="sections">教学班</el-radio-button
        ><el-radio-button value="courses">课程目录</el-radio-button
        ><el-radio-button value="terms">学期与轮次</el-radio-button>
      </el-radio-group>
    </div>
    <CatalogDirectory v-if="tab !== 'sections'" :mode="tab" />
    <div v-else class="teaching-card teaching-stack">
      <div class="teaching-head">
        <h3>{{ current?.name ?? '教学班' }}</h3>
        <el-button type="primary" :disabled="!current" @click="edit(null)">新建教学班</el-button>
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
        :data="rows"
        empty-text="没有符合条件的教学班"
        row-key="id"
      >
        <el-table-column label="教学班" min-width="170">
          <template #default="{ row }">
            <strong>{{ row.name }}</strong>
            <div class="teaching-caption">{{ row.code }} · {{ row.classCode }} 班</div>
          </template>
        </el-table-column>
        <el-table-column label="教师与校区" min-width="150">
          <template #default="{ row }">{{ row.teacher }} · {{ row.campus }}</template>
        </el-table-column>
        <el-table-column label="安排" min-width="110">
          <template #default="{ row }">{{ timeText[row.timeKind as TimeKind] }}</template>
        </el-table-column>
        <el-table-column label="人数 / 容量" min-width="110">
          <template #default="{ row }">{{ row.enrolled }} / {{ row.capacity }}</template>
        </el-table-column>
        <el-table-column label="状态" min-width="90">
          <template #default="{ row }">{{ statusText[row.status as Status] }}</template>
        </el-table-column>
        <!-- @vue-generic {import('@cms/shared/teaching/catalog').Section} -->
        <el-table-column label="操作" min-width="230">
          <template #default="{ row }">
            <div class="teaching-actions">
              <el-button link type="primary" @click="inspect(row, 'preview')">{{
                row.status === 'DRAFT' ? '预览与发布' : '查看详情'
              }}</el-button>
              <el-button v-if="row.status !== 'CANCELLED'" link @click="edit(row)">{{
                row.status === 'DRAFT' ? '编辑草稿' : '选课规则'
              }}</el-button>
              <el-button v-if="row.status === 'PUBLISHED'" link @click="inspect(row, 'close')"
                >结选</el-button
              >
              <el-button
                v-if="row.status !== 'CANCELLED'"
                link
                type="danger"
                @click="inspect(row, 'cancel')"
                >停开</el-button
              >
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <SectionEditor
      v-if="editor && current"
      :section="selected"
      :term-id="current.id"
      :week-count="current.weekCount"
      @saved="saved"
      @close="editor = false"
    />
    <SectionReview
      v-if="review && selected"
      :section="selected"
      :mode="review"
      @saved="saved"
      @close="review = null"
    />
  </section>
</template>
