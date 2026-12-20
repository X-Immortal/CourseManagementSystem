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
import { catalogApi, localDateTime, type Course, type Term } from '@cms/shared/teaching/catalog';
import { useTeachingAction, useTeachingQuery } from '@cms/shared/teaching/useTeaching';

const props = defineProps<{ mode: 'courses' | 'terms' }>();
const portal = usePortal();
const api = catalogApi(portal.api);
const {
  data: directory,
  error,
  reload,
} = useTeachingQuery(
  computed(() => props.mode),
  async (mode) => ({
    courses: mode === 'courses' ? await api.courses() : [],
    terms: mode === 'terms' ? await api.terms() : [],
  }),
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
const term = ref({
  id: 0,
  name: '',
  startsOn: '',
  weekCount: 18,
  enrollmentOpens: '',
  enrollmentCloses: '',
});
const courses = computed(() => {
  const needle = query.value.trim().toLowerCase();
  return (
    directory.value?.courses.filter(
      (c) =>
        !needle || (c.code + c.name + c.department + c.category).toLowerCase().includes(needle),
    ) ?? []
  );
});
const pagedCourses = computed(() => {
  const start = (page.value - 1) * pageSize.value;
  return courses.value.slice(start, start + pageSize.value);
});
watch([() => props.mode, portal.termId], () => {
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
function editTerm(item?: Term) {
  term.value = item
    ? {
        ...item,
        enrollmentOpens: localDateTime(item.enrollmentOpens),
        enrollmentCloses: localDateTime(item.enrollmentCloses),
      }
    : { id: 0, name: '', startsOn: '', weekCount: 18, enrollmentOpens: '', enrollmentCloses: '' };
  failure.value = '';
  dialog.value = true;
}
function save() {
  void run(async () => {
    if (props.mode === 'courses') {
      const { id, ...fields } = course.value;
      await api.saveCourse(id, fields);
    } else {
      const { id, enrollmentOpens, enrollmentCloses, ...fields } = term.value;
      const saved = await api.saveTerm(id, {
        ...fields,
        enrollmentOpens: new Date(enrollmentOpens).toISOString(),
        enrollmentCloses: new Date(enrollmentCloses).toISOString(),
      });
      await portal.reloadTerms();
      if (!id) await portal.selectTerm(saved);
    }
    dialog.value = false;
    await reload();
  }, '已保存');
}
</script>
<template>
  <section class="teaching-card teaching-stack">
    <div class="teaching-head">
      <h3>
        {{
          mode === 'courses'
            ? `课程目录（共 ${courses.length} 门）`
            : `学期列表（共 ${directory?.terms.length ?? 0} 个）`
        }}
      </h3>
    </div>
    <div v-if="error" role="alert" class="teaching-error">
      {{ error }} <el-button @click="reload">重试</el-button>
    </div>
    <template v-if="mode === 'courses'">
      <el-input
        v-model="query"
        clearable
        aria-label="查找课程"
        placeholder="搜索课号、课名、单位或类别"
      />
      <el-table v-if="!error" :data="pagedCourses" empty-text="没有匹配的课程" row-key="id">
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
      <div v-if="!error && courses.length > 0" style="display: flex; justify-content: flex-end">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="[20, 50, 100]"
          :total="courses.length"
          layout="total, sizes, prev, pager, next"
        />
      </div>
    </template>
    <el-table v-else-if="!error" :data="directory?.terms ?? []" empty-text="暂无学期" row-key="id">
      <el-table-column prop="name" label="学期" min-width="160" />
      <el-table-column prop="startsOn" label="开学日期" min-width="120" />
      <el-table-column prop="weekCount" label="教学周" width="85" />
      <el-table-column label="补选窗口（本地时间）" min-width="260">
        <template #default="{ row }">
          {{ new Date(row.enrollmentOpens).toLocaleString() }} —
          {{ new Date(row.enrollmentCloses).toLocaleString() }}
        </template>
      </el-table-column>
      <!-- @vue-generic {import('@cms/shared/teaching/catalog').Term} -->
      <el-table-column label="操作" width="90">
        <template #default="{ row }"
          ><el-button link type="primary" @click="editTerm(row)">编辑</el-button></template
        >
      </el-table-column>
    </el-table>
    <el-dialog
      v-model="dialog"
      class="teaching-dialog"
      :title="mode === 'courses' ? '课程资料' : '学期与补选窗口'"
    >
      <form @submit.prevent="save">
        <div v-if="mode === 'courses'" class="teaching-form">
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
        <div v-else class="teaching-form">
          <div class="teaching-field">
            <span>学期名称</span><el-input v-model.trim="term.name" required />
          </div>
          <div class="teaching-field">
            <span>开学日期</span><el-input v-model="term.startsOn" type="date" required />
          </div>
          <div class="teaching-field">
            <span>教学周数</span>
            <el-input-number v-model="term.weekCount" :min="1" :max="32" style="width: 100%" />
          </div>
          <div class="teaching-field">
            <span>补选开始</span>
            <el-input v-model="term.enrollmentOpens" type="datetime-local" required />
          </div>
          <div class="teaching-field">
            <span>补选结束</span>
            <el-input v-model="term.enrollmentCloses" type="datetime-local" required />
          </div>
        </div>
        <p v-if="failure" role="alert" class="teaching-error">{{ failure }}</p>
        <el-button type="primary" native-type="submit" :loading="busy">保存</el-button>
      </form>
    </el-dialog>
  </section>
</template>
