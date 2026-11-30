<script setup lang="ts">
import { ElButton, ElDialog, ElEmpty } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  catalogApi,
  localDateTime,
  type Course,
  type Term,
} from '../../../../packages/shared/src/teaching/catalog';
import {
  useTeachingAction,
  useTeachingQuery,
} from '../../../../packages/shared/src/teaching/useTeaching';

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
const courses = computed(
  () =>
    directory.value?.courses.filter((c) =>
      (c.code + c.name + c.department + c.category).includes(query.value.trim()),
    ) ?? [],
);
watch([() => props.mode, portal.termId], () => {
  dialog.value = false;
  query.value = '';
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
      <h3>{{ mode === 'courses' ? '课程目录' : '学期与补选轮次' }}</h3>
      <el-button type="primary" @click="mode === 'courses' ? editCourse() : editTerm()">{{
        mode === 'courses' ? '新增课程' : '新增学期'
      }}</el-button>
    </div>
    <div v-if="error" role="alert" class="teaching-error">
      {{ error }} <el-button @click="reload">重试</el-button>
    </div>
    <template v-if="mode === 'courses'">
      <input
        v-model="query"
        class="teaching-search"
        aria-label="查找课程"
        placeholder="搜索课号、课名、单位或类别"
      />
      <div class="teaching-scroll">
        <table class="teaching-table">
          <thead>
            <tr>
              <th>课程号</th>
              <th>课程名称</th>
              <th>开课单位</th>
              <th>类别</th>
              <th>学分</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="c in courses" :key="c.id">
              <td>{{ c.code }}</td>
              <td>{{ c.name }}</td>
              <td>{{ c.department }}</td>
              <td>{{ c.category }}</td>
              <td>{{ c.credits }}</td>
              <td><el-button link type="primary" @click="editCourse(c)">编辑</el-button></td>
            </tr>
          </tbody>
        </table>
      </div>
      <el-empty v-if="directory && !courses.length" description="没有匹配的课程" />
    </template>
    <div v-else class="teaching-scroll">
      <table class="teaching-table">
        <thead>
          <tr>
            <th>学期</th>
            <th>开学日期</th>
            <th>教学周</th>
            <th>补选窗口（本地时间）</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="t in directory?.terms" :key="t.id">
            <td>{{ t.name }}</td>
            <td>{{ t.startsOn }}</td>
            <td>{{ t.weekCount }}</td>
            <td>
              {{ new Date(t.enrollmentOpens).toLocaleString() }} —
              {{ new Date(t.enrollmentCloses).toLocaleString() }}
            </td>
            <td><el-button link type="primary" @click="editTerm(t)">编辑</el-button></td>
          </tr>
        </tbody>
      </table>
    </div>
    <el-dialog
      v-model="dialog"
      class="teaching-dialog"
      :title="mode === 'courses' ? '课程资料' : '学期与补选窗口'"
    >
      <form @submit.prevent="save">
        <div v-if="mode === 'courses'" class="teaching-form">
          <label>课程号<input v-model.trim="course.code" required /></label
          ><label>课程名称<input v-model.trim="course.name" required /></label>
          <label>开课单位<input v-model.trim="course.department" required /></label
          ><label>课程类别<input v-model.trim="course.category" required /></label>
          <label
            >学分<input
              v-model.number="course.credits"
              type="number"
              min="0"
              max="999.99"
              step=".01"
              required
          /></label>
          <label class="teaching-full">课程简介<textarea v-model="course.description" /></label>
        </div>
        <div v-else class="teaching-form">
          <label>学期名称<input v-model.trim="term.name" required /></label
          ><label>开学日期<input v-model="term.startsOn" type="date" required /></label>
          <label
            >教学周数<input v-model.number="term.weekCount" type="number" min="1" max="32" required
          /></label>
          <label
            >补选开始<input v-model="term.enrollmentOpens" type="datetime-local" required
          /></label>
          <label
            >补选结束<input v-model="term.enrollmentCloses" type="datetime-local" required
          /></label>
        </div>
        <p v-if="failure" role="alert" class="teaching-error">{{ failure }}</p>
        <el-button type="primary" native-type="submit" :loading="busy">保存</el-button>
      </form>
    </el-dialog>
  </section>
</template>
