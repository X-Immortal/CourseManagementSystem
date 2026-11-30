<script setup lang="ts">
import { ElButton, ElDialog, ElInputNumber, ElTable, ElTableColumn } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  progressApi,
  statusLabels,
  gradeText,
  GradeEditor,
  ResultHistory,
  useProgressAction,
  useProgressQuery,
  type Decision,
  type Entry,
  type Grade,
  type Options,
  type Status,
} from '@cms/shared/progress';
const props = defineProps<{ options: Options }>();
const { api, termId, refreshContext } = usePortal();
const client = progressApi(api);
const { data, loading, error: readError, reload } = useProgressQuery(termId, client.entries);
const { busy, error, message, perform } = useProgressAction();
type Operation = 'register' | 'confirm' | 'return' | 'correct';
const form = ref<Operation | null>(null);
const selected = ref<Entry | null>(null);
const student = ref<number | null>(null),
  course = ref<number | null>(null);
const grade = ref<Grade>({ score: null, gradeLabel: null, passed: true });
const adjust = ref(false),
  credits = ref<number | undefined>(),
  ruleNote = ref(''),
  pendingReason = ref(''),
  reason = ref('');
const needle = ref(''),
  filter = ref<Status | ''>('');
const rows = computed(
  () =>
    data.value?.filter(
      (r) =>
        (!filter.value || r.status === filter.value) &&
        (r.courseCode + r.courseName + r.studentName).includes(needle.value.trim()),
    ) || [],
);
const history = ref<number | null>(null);
watch(termId, () => {
  form.value = null;
  history.value = null;
});
const titles = {
  register: '直接登记并确认',
  confirm: '确认修读结果',
  return: '退回教师修改',
  correct: '更正已确认结果',
};
function open(mode: Operation, row: Entry | null = null) {
  form.value = mode;
  selected.value = row;
  student.value = row?.studentId ?? null;
  course.value = row?.courseId ?? null;
  grade.value = {
    score: row?.score ?? null,
    gradeLabel: row?.gradeLabel ?? null,
    passed: row?.passed ?? true,
  };
  adjust.value = false;
  credits.value = undefined;
  ruleNote.value = '';
  pendingReason.value = '';
  reason.value = '';
  error.value = '';
}
async function save() {
  const mode = form.value,
    r = selected.value,
    t = termId.value;
  if (!mode || !t) return;
  const decision: Decision | null = adjust.value
    ? { credits: credits.value, ruleNote: ruleNote.value, pendingReason: pendingReason.value }
    : null;
  if (
    await perform(titles[mode] + '已保存。', async () => {
      if (mode === 'register' && student.value && course.value)
        return client.register(student.value, t, course.value, grade.value, decision);
      if (mode === 'register' || !r) throw Error('请选择学生和课程');
      if (mode === 'confirm') return client.confirm(r.id, decision);
      if (mode === 'return') return client.sendBack(r.id, reason.value);
      return client.correct(r.id, grade.value, decision, reason.value);
    })
  ) {
    form.value = null;
    reload();
    void refreshContext();
  }
}
</script>
<template>
  <section>
    <div class="toolbar">
      <label>学生或课程 <input v-model="needle" placeholder="姓名、课名或课号" /></label>
      <label
        >状态
        <select v-model="filter">
          <option value="">全部状态</option>
          <option v-for="(label, key) in statusLabels" :key="key" :value="key">{{ label }}</option>
        </select></label
      >
      <el-button type="primary" :disabled="!termId" @click="open('register')">直接登记</el-button>
    </div>
    <p v-if="message" role="status">{{ message }}</p>
    <p v-if="loading">正在读取修读结果…</p>
    <p v-if="readError" role="alert">{{ readError }} <el-button @click="reload">重试</el-button></p>
    <el-table v-if="data" :data="rows" empty-text="本学期没有符合条件的修读结果">
      <el-table-column label="学生 / 课程" min-width="210"
        ><template #default="{ row }"
          ><strong>{{ row.studentName }} · {{ row.courseName }}</strong>
          <p>
            {{ row.courseCode }} · {{ row.classCode ? row.classCode + ' 班' : '直接登记' }}
          </p></template
        ></el-table-column
      >
      <el-table-column label="考核结果" min-width="140"
        ><template #default="{ row }">{{
          gradeText(row.score, row.gradeLabel, row.passed)
        }}</template></el-table-column
      >
      <el-table-column label="复核与认定" min-width="160"
        ><template #default="{ row }"
          >{{ statusLabels[row.status as Status] }}
          <p>{{ row.categoryPath || row.pendingReason || row.reviewNote }}</p>
          <span v-if="row.status === 'CONFIRMED'"
            >{{ row.recognizedCredits ?? '—' }} 学分 · {{ row.confirmedName }}</span
          ></template
        ></el-table-column
      >
      <!-- @vue-generic {import('@cms/shared/progress').Entry} -->
      <el-table-column label="操作" min-width="160"
        ><template #default="{ row }"
          ><template v-if="row.status === 'SUBMITTED'"
            ><el-button @click="open('confirm', row)">确认</el-button
            ><el-button @click="open('return', row)">退回</el-button></template
          ><template v-if="row.status === 'CONFIRMED'"
            ><el-button @click="open('correct', row)">更正</el-button
            ><el-button @click="history = row.id">更正记录</el-button></template
          ></template
        ></el-table-column
      >
    </el-table>
    <el-dialog
      :model-value="!!history"
      title="更正记录"
      width="min(600px,94vw)"
      @close="history = null"
      ><ResultHistory v-if="history" :id="history" role="admin"
    /></el-dialog>
    <el-dialog
      :model-value="!!form"
      :title="form ? titles[form] : ''"
      width="min(650px,94vw)"
      :close-on-click-modal="false"
      @close="form = null"
    >
      <form v-if="form" @submit.prevent="save">
        <p v-if="selected">
          <strong
            >{{ selected.studentName }} · {{ selected.courseCode }}
            {{ selected.courseName }}</strong
          >
          · {{ gradeText(selected.score, selected.gradeLabel, selected.passed) }}
        </p>
        <div v-if="form === 'register'" class="fields">
          <label
            >学生<select v-model="student" required>
              <option :value="null" disabled>选择学生</option>
              <option v-for="s in props.options.students" :key="s.id" :value="s.id">
                {{ s.username }} · {{ s.displayName }}
              </option>
            </select></label
          >
          <label
            >课程<select v-model="course" required>
              <option :value="null" disabled>选择课程</option>
              <option v-for="c in props.options.courses" :key="c.id" :value="c.id">
                {{ c.code }} · {{ c.name }}
              </option>
            </select></label
          >
        </div>
        <GradeEditor v-if="form === 'register' || form === 'correct'" v-model="grade" />
        <template v-if="form !== 'return'">
          <p>
            {{
              form === 'correct'
                ? '仅更正考核结果时沿用已确认的归属与规则。'
                : '确认时按学生当前适用版本和课程池规则认定。未配置归属的课程进入待认定。'
            }}
          </p>
          <label
            ><input v-model="adjust" type="checkbox" />按当前方案重新核定学分或标记待认定</label
          >
          <div v-if="adjust" class="fields">
            <label
              >认定学分<el-input-number
                v-model="credits"
                :min="0"
                :max="999.99"
                :precision="2"
                placeholder="按方案"
            /></label>
            <label>认定依据<input v-model="ruleNote" :required="credits != null" /></label
            ><label>待认定原因<input v-model="pendingReason" placeholder="留空按方案认定" /></label>
          </div>
        </template>
        <label v-if="form === 'return' || form === 'correct'" class="reason"
          >{{ form === 'return' ? '退回原因' : '更正依据'
          }}<textarea v-model="reason" required rows="3" maxlength="600" />
        </label>
        <p v-if="error" role="alert">{{ error }}</p>
        <el-button type="primary" native-type="submit" :disabled="busy">{{
          titles[form]
        }}</el-button>
      </form>
    </el-dialog>
  </section>
</template>
<style scoped>
.toolbar,
.fields {
  display: flex;
  align-items: end;
  flex-wrap: wrap;
  gap: 12px;
  margin: 12px 0;
}
.fields label,
.reason {
  display: grid;
  gap: 4px;
}
.reason {
  margin: 12px 0;
}
input:not([type='checkbox']),
select,
textarea {
  padding: 7px;
  font: inherit;
  max-width: 100%;
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
}
form > .el-button {
  margin-top: 16px;
}
</style>
