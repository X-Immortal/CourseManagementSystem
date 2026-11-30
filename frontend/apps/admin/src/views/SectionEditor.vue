<script setup lang="ts">
import { ElButton, ElDialog } from 'element-plus';
import { onMounted, reactive, ref } from 'vue';
import { apiErrorMessage, usePortal } from '@cms/shared';
import {
  catalogApi,
  localDateTime,
  timeText,
  weekday,
  type Course,
  type Teacher,
  type Meeting,
  type TimeKind,
  type Section,
} from '../../../../packages/shared/src/teaching/catalog';
import { useTeachingAction } from '../../../../packages/shared/src/teaching/useTeaching';

const props = defineProps<{ section: Section | null; termId: number; weekCount: number }>();
const emit = defineEmits<{ saved: []; close: [] }>();
const api = catalogApi(usePortal().api);
const { busy, failure, run } = useTeachingAction();
const rulesOnly = props.section && props.section.status !== 'DRAFT';
const loaded = ref(false);
const courses = ref<Course[]>([]);
const teachers = ref<Teacher[]>([]);
const s = props.section;
const form = reactive({
  courseId: s?.courseId ?? 0,
  teacherId: s?.teacherId ?? 0,
  classCode: s?.classCode ?? '',
  campus: s?.campus ?? '',
  timeKind: s?.timeKind ?? ('FIXED' as TimeKind),
  capacity: s?.capacity ?? 30,
  requiredMajor: s?.requiredMajor ?? '',
  requiredYear: s?.requiredYear?.toString() ?? '',
  addDeadline: localDateTime(s?.addDeadline ?? null),
  dropDeadline: localDateTime(s?.dropDeadline ?? null),
});
const meetings = ref<Meeting[]>([]);
const allWeeks = Array.from({ length: props.weekCount }, (_, i) => i + 1);
async function load() {
  failure.value = '';
  try {
    if (!rulesOnly) {
      const [catalog, staff, detail] = await Promise.all([
        api.courses(),
        api.teachers(),
        s ? api.details('admin', s.id) : null,
      ]);
      courses.value = catalog;
      teachers.value = staff;
      meetings.value = detail?.meetings ?? [];
    }
    loaded.value = true;
  } catch (e) {
    failure.value = apiErrorMessage(e);
  }
}
onMounted(load);
function addMeeting() {
  meetings.value.push({
    weekday: 1,
    firstPeriod: 1,
    lastPeriod: 2,
    weeks: [...allWeeks],
    room: '',
  });
}
function save() {
  void run(async () => {
    const rules = {
      capacity: form.capacity,
      requiredMajor: form.requiredMajor.trim() || null,
      requiredYear: form.requiredYear ? Number(form.requiredYear) : null,
      addDeadline: form.addDeadline ? new Date(form.addDeadline).toISOString() : null,
      dropDeadline: form.dropDeadline ? new Date(form.dropDeadline).toISOString() : null,
    };
    if (rulesOnly && s) await api.rules(s.id, rules);
    else
      await api.saveDraft(s?.id ?? null, {
        termId: props.termId,
        courseId: form.courseId,
        teacherId: form.teacherId,
        campus: form.campus,
        classCode: form.classCode,
        timeKind: form.timeKind,
        rules,
        meetings:
          form.timeKind === 'FIXED'
            ? meetings.value.map(({ weekday, firstPeriod, lastPeriod, weeks, room }) => ({
                weekday,
                firstPeriod,
                lastPeriod,
                weeks,
                room,
              }))
            : [],
      });
    emit('saved');
  }, '已保存开课设置');
}
</script>
<template>
  <el-dialog
    :model-value="true"
    class="teaching-dialog"
    :title="rulesOnly ? '调整选课规则' : section ? '编辑开课草稿' : '新建教学班'"
    @close="emit('close')"
  >
    <p v-if="failure" role="alert" class="teaching-error">
      {{ failure }} <el-button v-if="!loaded" @click="load">重试</el-button>
    </p>
    <form v-if="loaded" @submit.prevent="save">
      <div class="teaching-form">
        <template v-if="!rulesOnly">
          <label
            >课程<select v-model="form.courseId" required>
              <option :value="0" disabled>请选择课程</option>
              <option v-for="c in courses" :key="c.id" :value="c.id">
                {{ c.code }} · {{ c.name }}
              </option>
            </select></label
          >
          <label
            >教师<select v-model="form.teacherId" required>
              <option :value="0" disabled>请选择教师</option>
              <option v-for="t in teachers" :key="t.id" :value="t.id">{{ t.name }}</option>
            </select></label
          >
          <label>教学班号<input v-model.trim="form.classCode" required /></label
          ><label>校区<input v-model.trim="form.campus" required /></label>
        </template>
        <label
          >容量<input
            v-model.number="form.capacity"
            type="number"
            :min="Math.max(1, section?.enrolled ?? 0)"
            required
        /></label>
        <label>限选专业<input v-model.trim="form.requiredMajor" placeholder="不限专业" /></label>
        <label
          >限选入学年级<input
            v-model="form.requiredYear"
            type="number"
            min="1900"
            max="2200"
            placeholder="不限年级"
        /></label>
        <label>逐班补选截止<input v-model="form.addDeadline" type="datetime-local" /></label>
        <label>逐班退选截止<input v-model="form.dropDeadline" type="datetime-local" /></label>
        <label v-if="!rulesOnly"
          >时间类型<select v-model="form.timeKind">
            <option v-for="(name, value) in timeText" :key="value" :value="value">
              {{ name }}
            </option>
          </select></label
        >
      </div>
      <section v-if="!rulesOnly && form.timeKind === 'FIXED'" class="teaching-stack">
        <div class="teaching-head">
          <h3>固定课时</h3>
          <el-button @click="addMeeting">添加课时</el-button>
        </div>
        <div v-for="(m, i) in meetings" :key="i" class="teaching-card">
          <div class="teaching-form">
            <label
              >星期<select v-model="m.weekday">
                <option v-for="d in 7" :key="d" :value="d">{{ weekday(d) }}</option>
              </select></label
            >
            <label
              >起始节<input v-model.number="m.firstPeriod" type="number" min="1" max="12" required
            /></label>
            <label
              >结束节<input
                v-model.number="m.lastPeriod"
                type="number"
                :min="m.firstPeriod"
                max="12"
                required
            /></label>
            <label>教室<input v-model.trim="m.room" required /></label>
          </div>
          <div class="teaching-head">
            <strong>上课周次</strong>
            <div class="teaching-actions">
              <el-button link @click="m.weeks = [...allWeeks]">全部</el-button
              ><el-button link @click="m.weeks = allWeeks.filter((w) => w % 2 === 1)"
                >单周</el-button
              >
              <el-button link @click="m.weeks = allWeeks.filter((w) => w % 2 === 0)">双周</el-button
              ><el-button link type="danger" @click="meetings.splice(i, 1)">移除课时</el-button>
            </div>
          </div>
          <div class="teaching-weeks">
            <label v-for="w in allWeeks" :key="w"
              ><input v-model="m.weeks" type="checkbox" :value="w" />{{ w }}</label
            >
          </div>
        </div>
      </section>
      <p>
        <el-button type="primary" native-type="submit" :loading="busy"
          >保存{{ rulesOnly ? '规则' : '草稿' }}</el-button
        >
      </p>
    </form>
  </el-dialog>
</template>
