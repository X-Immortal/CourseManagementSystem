<script setup lang="ts">
import { ElButton, ElEmpty, ElRadioButton, ElRadioGroup } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  catalogApi,
  statusText,
  timeText,
  type Section,
} from '../../../../packages/shared/src/teaching/catalog';
import { useTeachingQuery } from '../../../../packages/shared/src/teaching/useTeaching';
import '../../../../packages/shared/src/teaching/TeachingPanel.css';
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
        <label
          >搜索教学班<input v-model="query" placeholder="课号、课名、教师、校区或班号"
        /></label>
        <label
          >开课状态<select v-model="filter">
            <option value="">全部状态</option>
            <option v-for="(label, status) in statusText" :key="status" :value="status">
              {{ label }}
            </option>
          </select></label
        >
      </div>
      <div v-if="error" role="alert" class="teaching-error">
        {{ error }} <el-button @click="reload">重试</el-button>
      </div>
      <div v-loading="loading" class="teaching-scroll">
        <table class="teaching-table">
          <thead>
            <tr>
              <th>教学班</th>
              <th>教师与校区</th>
              <th>安排</th>
              <th>人数 / 容量</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="s in rows" :key="s.id">
              <td>
                <strong>{{ s.name }}</strong>
                <div class="teaching-caption">{{ s.code }} · {{ s.classCode }} 班</div>
              </td>
              <td>{{ s.teacher }} · {{ s.campus }}</td>
              <td>{{ timeText[s.timeKind] }}</td>
              <td>{{ s.enrolled }} / {{ s.capacity }}</td>
              <td>{{ statusText[s.status] }}</td>
              <td>
                <div class="teaching-actions">
                  <el-button link type="primary" @click="inspect(s, 'preview')">{{
                    s.status === 'DRAFT' ? '预览与发布' : '查看详情'
                  }}</el-button>
                  <el-button v-if="s.status !== 'CANCELLED'" link @click="edit(s)">{{
                    s.status === 'DRAFT' ? '编辑草稿' : '选课规则'
                  }}</el-button>
                  <el-button v-if="s.status === 'PUBLISHED'" link @click="inspect(s, 'close')"
                    >结选</el-button
                  >
                  <el-button
                    v-if="s.status !== 'CANCELLED'"
                    link
                    type="danger"
                    @click="inspect(s, 'cancel')"
                    >停开</el-button
                  >
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <el-empty v-if="!loading && !error && !rows.length" description="没有符合条件的教学班" />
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
