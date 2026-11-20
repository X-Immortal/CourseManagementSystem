<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import {
  toApiClientError,
  type PortalAuthModule,
  type TeacherSectionListResponse,
  type TeacherSectionRoster,
  type TeacherRosterItem,
} from '@cms/shared';
const props = defineProps<{ authModule: PortalAuthModule }>();
const api = props.authModule.apiClient;
const route = useRoute(),
  router = useRouter();
const list = ref<TeacherSectionListResponse>({ terms: [], sections: [] }),
  panel = ref<TeacherSectionRoster | null>(null);
const termId = computed(() => Number(route.query.termId) || list.value.terms[0]?.id);
const sections = computed(() => list.value.sections.filter((s) => s.termId === termId.value));
const sectionId = computed(
  () =>
    sections.value.find((s) => s.sectionId === Number(route.query.sectionId))?.sectionId ??
    sections.value.find((s) => s.enrolledCount > 0)?.sectionId ??
    sections.value[0]?.sectionId,
);
const error = ref(''),
  success = ref(''),
  busy = ref(false),
  saving = ref(false);
let sequence = 0;
const states: Record<string, string> = {
  NOT_ENTERED: '未录入',
  DRAFT: '草稿',
  SUBMITTED: '待教务确认',
  CONFIRMED: '已确认',
  RETURNED: '已退回',
};
const editable = (row: TeacherRosterItem) =>
  ['NOT_ENTERED', 'DRAFT', 'RETURNED'].includes(row.status);
async function loadList() {
  error.value = '';
  try {
    list.value = (await api.get<TeacherSectionListResponse>('/teacher/progress/sections')).data;
  } catch (e) {
    error.value = toApiClientError(e).message;
  }
}
async function loadRoster() {
  const seq = ++sequence;
  panel.value = null;
  if (!sectionId.value) return;
  busy.value = true;
  try {
    const res = await api.get<TeacherSectionRoster>(
      '/teacher/progress/sections/' + sectionId.value,
    );
    if (seq === sequence) panel.value = res.data;
  } catch (e) {
    if (seq === sequence) error.value = toApiClientError(e).message;
  } finally {
    if (seq === sequence) busy.value = false;
  }
}
async function save(row: TeacherRosterItem, send: boolean) {
  if (!sectionId.value || saving.value) return;
  error.value = '';
  success.value = '';
  if (send && (row.passed === null || (row.score === null && !row.gradeLabel.trim()))) {
    error.value = '请先填写成绩与通过状态。';
    return;
  }
  const root = '/teacher/progress/sections/' + sectionId.value;
  saving.value = true;
  try {
    let res = await api.put<TeacherSectionRoster>(root + '/drafts', {
      items: [
        {
          studentId: row.studentId,
          score: row.score ?? null,
          gradeLabel: row.gradeLabel,
          passed: row.passed,
          teacherNote: row.teacherNote,
        },
      ],
    });
    if (send)
      res = await api.post<TeacherSectionRoster>(root + '/submit', { studentIds: [row.studentId] });
    const updated = res.data.roster.find((item) => item.studentId === row.studentId);
    if (updated) Object.assign(row, updated);
    if (panel.value) panel.value.section = res.data.section;
    success.value = row.studentName + '的成绩' + (send ? '已提交教务确认' : '已保存为草稿');
    await loadList();
  } catch (e) {
    error.value = toApiClientError(e).message;
  } finally {
    saving.value = false;
  }
}
function selectTerm(id: number) {
  void router.replace({ query: { ...route.query, termId: id, sectionId: undefined } });
}
function selectSection(id: number) {
  void router.replace({ query: { ...route.query, sectionId: id } });
}
function scoreChanged(row: TeacherRosterItem, value: number | undefined) {
  row.score = value ?? null;
  if (typeof value === 'number') {
    row.passed = value >= 60;
    row.gradeLabel = String(value);
  }
}
onMounted(loadList);
watch(
  sectionId,
  () => {
    success.value = '';
    void loadRoster();
  },
  { immediate: true },
);
</script>
<template>
  <section class="grades">
    <header>
      <h1>修读结果提交</h1>
      <el-select aria-label="学期" :model-value="termId" :disabled="saving" @change="selectTerm"
        ><el-option v-for="t in list.terms" :key="t.id" :value="t.id" :label="t.name"
      /></el-select>
    </header>
    <el-alert v-if="error" :title="error" type="error" show-icon @close="error = ''"
      ><el-button
        text
        @click="
          loadList();
          loadRoster();
        "
        >重新加载</el-button
      ></el-alert
    ><el-alert v-if="success" :title="success" type="success" show-icon @close="success = ''" />
    <div class="panel">
      <label
        >任课教学班
        <el-select
          aria-label="任课教学班"
          :model-value="sectionId"
          :disabled="saving"
          @change="selectSection"
          ><el-option
            v-for="s in sections"
            :key="s.sectionId"
            :value="s.sectionId"
            :label="s.courseName + ' · ' + s.classCode + ' 班 · ' + s.courseCode" /></el-select
      ></label>
      <div v-if="panel">
        <h2>{{ panel.section.courseName }} · {{ panel.section.classCode }} 班</h2>
        <p>
          {{ panel.section.campus }} · {{ panel.section.enrolledCount }} 名学生 ·
          {{ panel.section.submittedCount }} 份待确认 · {{ panel.section.confirmedCount }} 份已确认
        </p>
        <article v-for="row in panel.roster" :key="row.studentId">
          <div class="line">
            <strong
              >{{ row.studentName }} <small>{{ row.studentUsername }}</small></strong
            ><el-tag>{{ states[row.status] ?? row.status }}</el-tag>
          </div>
          <el-alert
            v-if="row.reviewNote"
            :title="'复核意见 · ' + row.reviewNote"
            :closable="false"
          />
          <div v-if="editable(row)" class="editor">
            <label
              >分数<el-input-number
                :model-value="row.score ?? undefined"
                :min="0"
                :max="100"
                :precision="2"
                :controls="false"
                aria-label="分数"
                @update:model-value="scoreChanged(row, $event)"
            /></label>
            <label
              >成绩等级<el-input v-model="row.gradeLabel" maxlength="32" placeholder="分数或等级"
            /></label>
            <label
              >通过状态<el-select v-model="row.passed" aria-label="通过状态"
                ><el-option label="通过" :value="true" /><el-option
                  label="未通过"
                  :value="false" /></el-select></label
            ><label
              >教师备注<el-input v-model="row.teacherNote" maxlength="300" placeholder="选填"
            /></label>
            <div class="actions">
              <el-button :disabled="saving" @click="save(row, false)">保存草稿</el-button
              ><el-button type="primary" :loading="saving" @click="save(row, true)"
                >提交复核</el-button
              >
            </div>
          </div>
          <p v-else>
            {{ row.gradeLabel || row.score }} · {{ row.passed ? '通过' : '未通过' }}
            <span v-if="row.teacherNote"> · {{ row.teacherNote }}</span>
          </p>
        </article>
        <el-empty v-if="!panel.roster.length" description="这个教学班还没有正式已选学生" />
      </div>
      <p v-else>{{ busy ? '正在读取名单…' : '本学期暂无任课教学班' }}</p>
    </div>
  </section>
</template>
<style scoped>
.grades {
  display: grid;
  gap: 14px;
}
header,
.line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
header .el-select {
  width: 220px;
}
h1,
h2 {
  margin: 0;
  color: #18364f;
}
h1 {
  font-size: 24px;
}
h2 {
  font-size: 18px;
  margin-top: 20px;
}
p,
small {
  color: #536579;
}
.panel {
  background: white;
  border: 1px solid #d7e0ea;
  border-radius: 7px;
  padding: 20px;
}
.panel > label {
  display: flex;
  align-items: center;
  gap: 12px;
}
.panel > label .el-select {
  width: min(100%, 360px);
}
article {
  border-top: 1px solid #dae2ec;
  padding: 16px 0;
}
.editor {
  display: flex;
  align-items: end;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: 12px;
}
.editor label {
  display: grid;
  gap: 4px;
  max-width: 200px;
}
.editor .el-select {
  width: 115px;
}
.actions {
  display: flex;
  gap: 6px;
}
.actions .el-button {
  margin: 0;
}
</style>
