<script setup lang="ts">
import {
  ElButton,
  ElDialog,
  ElInput,
  ElInputNumber,
  ElPagination,
  ElTable,
  ElTableColumn,
} from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import { catalogApi, type Course } from '@cms/shared/teaching/catalog';
import { useTeachingAction, useTeachingQuery } from '@cms/shared/teaching/useTeaching';

const portal = usePortal();
const api = catalogApi(portal.api);
const {
  data: directory,
  error,
  reload,
} = useTeachingQuery(
  computed(() => 'courses'),
  () => api.courses(),
);
const { busy, failure, run } = useTeachingAction();
const query = ref('');
const page = ref(1);
const pageSize = ref(20);
const dialog = ref(false);
const course = ref({
  id: 0,
  code: '',
  name: '',
  credits: 0,
  department: '',
  category: '',
  description: '',
});
const courses = computed(() => {
  const needle = query.value.trim().toLowerCase();
  return (
    directory.value?.filter(
      (c) =>
        !needle || (c.code + c.name + c.department + c.category).toLowerCase().includes(needle),
    ) ?? []
  );
});
const pagedCourses = computed(() => {
  const start = (page.value - 1) * pageSize.value;
  return courses.value.slice(start, start + pageSize.value);
});
watch(portal.termId, () => {
  dialog.value = false;
  query.value = '';
  page.value = 1;
});
watch(query, () => {
  page.value = 1;
});

function editCourse(item?: Course) {
  course.value = item
    ? { ...item }
    : { id: 0, code: '', name: '', credits: 0, department: '', category: '', description: '' };
  failure.value = '';
  dialog.value = true;
}
function save() {
  void run(async () => {
    const { id, ...fields } = course.value;
    await api.saveCourse(id, fields);
    dialog.value = false;
    await reload();
  }, '已保存');
}
</script>
<template>
  <section class="teaching-card teaching-stack">
    <div class="teaching-head">
      <h3>课程目录（共 {{ courses.length }} 门）</h3>
    </div>
    <div v-if="error" role="alert" class="teaching-error">
      {{ error }} <el-button @click="reload">重试</el-button>
    </div>
    <template v-else>
      <el-input
        v-model="query"
        clearable
        aria-label="查找课程"
        placeholder="搜索课号、课名、单位或类别"
      />
      <el-table :data="pagedCourses" empty-text="没有匹配的课程" row-key="id">
        <el-table-column prop="code" label="课程号" min-width="110" />
        <el-table-column prop="name" label="课程名称" min-width="160" />
        <el-table-column prop="department" label="开课单位" min-width="140" />
        <el-table-column prop="category" label="类别" min-width="110" />
        <el-table-column prop="credits" label="学分" width="80" />
        <!-- @vue-generic {import('@cms/shared/teaching/catalog').Course} -->
        <el-table-column label="操作" width="90">
          <template #default="{ row }"
            ><el-button link type="primary" @click="editCourse(row)">编辑</el-button></template
          >
        </el-table-column>
      </el-table>
      <div v-if="courses.length > 0" style="display: flex; justify-content: flex-end">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="[20, 50, 100]"
          :total="courses.length"
          layout="total, sizes, prev, pager, next"
        />
      </div>
    </template>
    <el-dialog v-model="dialog" class="teaching-dialog" title="课程资料">
      <form @submit.prevent="save">
        <div class="teaching-form">
          <div class="teaching-field">
            <span>课程号</span><el-input v-model.trim="course.code" required />
          </div>
          <div class="teaching-field">
            <span>课程名称</span><el-input v-model.trim="course.name" required />
          </div>
          <div class="teaching-field">
            <span>开课单位</span><el-input v-model.trim="course.department" required />
          </div>
          <div class="teaching-field">
            <span>课程类别</span><el-input v-model.trim="course.category" required />
          </div>
          <div class="teaching-field">
            <span>学分</span>
            <el-input-number
              v-model="course.credits"
              :min="0"
              :max="999.99"
              :precision="2"
              :step="0.5"
              style="width: 100%"
            />
          </div>
          <div class="teaching-field teaching-full">
            <span>课程简介</span>
            <el-input v-model="course.description" type="textarea" :rows="3" />
          </div>
        </div>
        <p v-if="failure" role="alert" class="teaching-error">{{ failure }}</p>
        <el-button type="primary" native-type="submit" :loading="busy">保存</el-button>
      </form>
    </el-dialog>
  </section>
</template>
