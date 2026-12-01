<script setup lang="ts">
import {
  ElButton,
  ElCheckbox,
  ElCheckboxGroup,
  ElDialog,
  ElInput,
  ElInputNumber,
  ElOption,
  ElSelect,
} from 'element-plus';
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
} from '@cms/shared/teaching/catalog';
import { useTeachingAction } from '@cms/shared/teaching/useTeaching';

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
          <div class="teaching-field">
            <span>课程</span>
            <el-select
              :model-value="form.courseId || undefined"
              placeholder="请选择课程"
              style="width: 100%"
              @update:model-value="(val: number) => (form.courseId = val)"
            >
              <el-option
                v-for="c in courses"
                :key="c.id"
                :value="c.id"
                :label="`${c.code} · ${c.name}`"
              />
            </el-select>
          </div>
          <div class="teaching-field">
            <span>教师</span>
            <el-select
              :model-value="form.teacherId || undefined"
              placeholder="请选择教师"
              style="width: 100%"
              @update:model-value="(val: number) => (form.teacherId = val)"
            >
              <el-option v-for="t in teachers" :key="t.id" :value="t.id" :label="t.name" />
            </el-select>
          </div>
          <div class="teaching-field">
            <span>教学班号</span><el-input v-model.trim="form.classCode" required />
          </div>
          <div class="teaching-field">
            <span>校区</span><el-input v-model.trim="form.campus" required />
          </div>
        </template>
        <div class="teaching-field">
          <span>容量</span>
          <el-input-number
            v-model="form.capacity"
            :min="Math.max(1, section?.enrolled ?? 0)"
            style="width: 100%"
          />
        </div>
        <div class="teaching-field">
          <span>限选专业</span><el-input v-model.trim="form.requiredMajor" placeholder="不限专业" />
        </div>
        <div class="teaching-field">
          <span>限选入学年级</span>
          <el-input
            v-model="form.requiredYear"
            type="number"
            min="1900"
            max="2200"
            placeholder="不限年级"
          />
        </div>
        <div class="teaching-field">
          <span>逐班补选截止</span><el-input v-model="form.addDeadline" type="datetime-local" />
        </div>
        <div class="teaching-field">
          <span>逐班退选截止</span><el-input v-model="form.dropDeadline" type="datetime-local" />
        </div>
        <div v-if="!rulesOnly" class="teaching-field">
          <span>时间类型</span>
          <el-select v-model="form.timeKind" style="width: 100%">
            <el-option
              v-for="(name, value) in timeText"
              :key="value"
              :value="value"
              :label="name"
            />
          </el-select>
        </div>
      </div>
      <section v-if="!rulesOnly && form.timeKind === 'FIXED'" class="teaching-stack">
        <div class="teaching-head">
          <h3>固定课时</h3>
          <el-button @click="addMeeting">添加课时</el-button>
        </div>
        <div v-for="(m, i) in meetings" :key="i" class="teaching-card">
          <div class="teaching-form">
            <div class="teaching-field">
              <span>星期</span>
              <el-select v-model="m.weekday" style="width: 100%">
                <el-option v-for="d in 7" :key="d" :value="d" :label="weekday(d)" />
              </el-select>
            </div>
            <div class="teaching-field">
              <span>起始节</span>
              <el-input-number v-model="m.firstPeriod" :min="1" :max="12" style="width: 100%" />
            </div>
            <div class="teaching-field">
              <span>结束节</span>
              <el-input-number
                v-model="m.lastPeriod"
                :min="m.firstPeriod"
                :max="12"
                style="width: 100%"
              />
            </div>
            <div class="teaching-field">
              <span>教室</span><el-input v-model.trim="m.room" required />
            </div>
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
          <el-checkbox-group v-model="m.weeks" class="teaching-weeks">
            <el-checkbox v-for="w in allWeeks" :key="w" :value="w">{{ w }}</el-checkbox>
          </el-checkbox-group>
        </div>
      </section>
      <p>
        <el-button
          type="primary"
          native-type="submit"
          :loading="busy"
          :disabled="!rulesOnly && (!form.courseId || !form.teacherId)"
          >保存{{ rulesOnly ? '规则' : '草稿' }}</el-button
        >
      </p>
    </form>
  </el-dialog>
</template>
