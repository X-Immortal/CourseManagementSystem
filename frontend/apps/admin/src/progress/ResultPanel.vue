<script setup lang="ts">
import {
  ElButton,
  ElCheckbox,
  ElDialog,
  ElInput,
  ElInputNumber,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
} from 'element-plus';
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
  manualCategoryId = ref<number | null>(null),
  manualCredits = ref<number | null>(null),
  manualRuleNote = ref(''),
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
const manualCategories = computed(() => {
  const bound = props.options.students.find((s) => s.id === selected.value?.studentId)?.versionId;
  return props.options.categories.filter((c) => c.versionId === bound);
});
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
  manualCategoryId.value = null;
  manualCredits.value = null;
  manualRuleNote.value = '';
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
    ? {
        manualCategoryId: manualCategoryId.value,
        manualCredits: manualCredits.value,
        manualRuleNote: manualRuleNote.value || null,
        pendingReason: pendingReason.value || null,
      }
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
      <div class="field">
        <span>学生或课程</span>
        <el-input v-model="needle" clearable placeholder="姓名、课名或课号" style="width: 220px" />
      </div>
      <div class="field">
        <span>状态</span>
        <el-select v-model="filter" aria-label="状态" style="width: 150px">
          <el-option value="" label="全部状态" />
          <el-option v-for="(label, key) in statusLabels" :key="key" :value="key" :label="label" />
        </el-select>
      </div>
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
          <div class="field">
            <span>学生</span>
            <el-select v-model="student" placeholder="选择学生" style="width: 240px">
              <el-option
                v-for="s in props.options.students"
                :key="s.id"
                :value="s.id"
                :label="`${s.username} · ${s.displayName}`"
              />
            </el-select>
          </div>
          <div class="field">
            <span>课程</span>
            <el-select v-model="course" placeholder="选择课程" style="width: 240px">
              <el-option
                v-for="c in props.options.courses"
                :key="c.id"
                :value="c.id"
                :label="`${c.code} · ${c.name}`"
              />
            </el-select>
          </div>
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
          <el-checkbox v-model="adjust">人工个案认定（指定要求节点并填写规则依据）</el-checkbox>
          <div v-if="adjust" class="fields">
            <div class="field">
              <span>人工认定到要求节点</span>
              <el-select
                v-model="manualCategoryId"
                clearable
                placeholder="当前方案的要求节点"
                style="width: 280px"
              >
                <el-option
                  v-for="c in manualCategories"
                  :key="c.id"
                  :value="c.id"
                  :label="c.path"
                />
              </el-select>
            </div>
            <div class="field">
              <span>人工认定学分（留空按目录）</span>
              <el-input-number
                v-model="manualCredits"
                :min="0"
                :max="999.99"
                :precision="2"
                placeholder="按目录学分"
              />
            </div>
            <div class="field">
              <span>人工认定依据（必填）</span>
              <el-input
                v-model="manualRuleNote"
                :required="manualCategoryId != null || manualCredits != null"
                placeholder="如：转专业特批、交换课程说明"
              />
            </div>
            <div class="field">
              <span>待认定原因</span>
              <el-input v-model="pendingReason" placeholder="留空按方案认定" />
            </div>
          </div>
        </template>
        <div v-if="form === 'return' || form === 'correct'" class="reason">
          <span>{{ form === 'return' ? '退回原因' : '更正依据' }}</span>
          <el-input v-model="reason" type="textarea" :rows="3" maxlength="600" required />
        </div>
        <p v-if="error" role="alert">{{ error }}</p>
        <el-button
          type="primary"
          native-type="submit"
          :disabled="busy || (form === 'register' && (!student || !course))"
          >{{ titles[form] }}</el-button
        >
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
.field,
.reason {
  display: grid;
  gap: 4px;
}
.reason {
  margin: 12px 0;
}
form > .el-button {
  margin-top: 16px;
}
</style>
