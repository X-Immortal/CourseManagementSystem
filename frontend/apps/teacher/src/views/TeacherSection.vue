<script setup lang="ts">
import { ElButton, ElDialog, ElEmpty, ElRadioButton, ElRadioGroup } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  catalogApi,
  meetingText,
  timeText,
  type Content,
  type Student,
} from '../../../../packages/shared/src/teaching/catalog';
import {
  useTeachingAction,
  useTeachingQuery,
} from '../../../../packages/shared/src/teaching/useTeaching';

const props = defineProps<{ id: number }>();
const emit = defineEmits<{ close: []; saved: [] }>();
const api = catalogApi(usePortal().api);
const { data, error, reload } = useTeachingQuery(
  computed(() => props.id),
  async (id) => {
    const [details, roster] = await Promise.all([api.details('teacher', id), api.roster(id)]);
    return { details, roster };
  },
);
const { busy, failure, run } = useTeachingAction();
const section = computed(() => data.value?.details.section);
const content = ref<Content>({ syllabus: '', assessment: '', calendar: '' });
watch(section, (s) => {
  if (s) content.value = { syllabus: s.syllabus, assessment: s.assessment, calendar: s.calendar };
});
const tab = ref<'content' | 'roster'>('content');
const keyword = ref('');
const source = ref('');
const sourceText: Record<Student['source'], string> = {
  SELF: '自选',
  ASSIGNED: '指选',
  REQUIRED: '必选',
};
const rows = computed(
  () =>
    data.value?.roster.filter(
      (s) =>
        (!source.value || source.value === s.source) &&
        [s.username, s.name, s.major, s.entryYear].join(' ').includes(keyword.value.trim()),
    ) ?? [],
);
function save() {
  void run(async () => {
    await api.content(props.id, content.value);
    await reload();
    emit('saved');
  }, '教学内容已更新');
}
</script>
<template>
  <el-dialog
    :model-value="true"
    class="teaching-dialog"
    :title="section ? section.name + ' · ' + section.classCode + ' 班' : '教学班'"
    @close="emit('close')"
  >
    <div v-if="error" role="alert" class="teaching-error">
      {{ error }} <el-button @click="reload">重试</el-button>
    </div>
    <div v-if="data && section" class="teaching-stack">
      <div>
        {{ section.termName }} · {{ section.campus }} · {{ section.code }} ·
        {{ section.credits }} 学分
      </div>
      <div v-if="section.timeKind === 'FIXED'">
        <div v-for="(m, i) in data.details.effective" :key="i">{{ meetingText(m) }}</div>
      </div>
      <div v-else>{{ timeText[section.timeKind] }}</div>
      <el-radio-group v-model="tab" aria-label="教学班详情"
        ><el-radio-button value="content">教学内容</el-radio-button
        ><el-radio-button value="roster"
          >有效名单（{{ data.roster.length }}）</el-radio-button
        ></el-radio-group
      >
      <form v-if="tab === 'content'" class="teaching-stack" @submit.prevent="save">
        <label class="teaching-field"
          >考核说明<textarea
            v-model="content.assessment"
            :readonly="section.status === 'CANCELLED'"
          />
        </label>
        <label class="teaching-field"
          >教学大纲<textarea
            v-model="content.syllabus"
            :readonly="section.status === 'CANCELLED'"
          />
        </label>
        <label class="teaching-field"
          >教学周历<textarea
            v-model="content.calendar"
            :readonly="section.status === 'CANCELLED'"
          />
        </label>
        <div class="teaching-head">
          <div class="teaching-caption">
            最近发布
            {{
              section.contentUpdatedAt
                ? new Date(section.contentUpdatedAt).toLocaleString()
                : '待发布'
            }}
          </div>
          <el-button
            v-if="section.status !== 'CANCELLED'"
            type="primary"
            native-type="submit"
            :loading="busy"
            >保存教学内容</el-button
          >
        </div>
        <p v-if="failure" role="alert" class="teaching-error">{{ failure }}</p>
      </form>
      <div v-else class="teaching-stack">
        <div class="teaching-form">
          <label>搜索名单<input v-model="keyword" placeholder="姓名、学号、专业或年级" /></label>
          <label
            >选课来源<select v-model="source">
              <option value="">全部来源</option>
              <option v-for="(label, key) in sourceText" :key="key" :value="key">
                {{ label }}
              </option>
            </select></label
          >
        </div>
        <div class="teaching-scroll">
          <table class="teaching-table">
            <thead>
              <tr>
                <th>学号</th>
                <th>姓名</th>
                <th>专业</th>
                <th>入学年级</th>
                <th>来源</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="s in rows" :key="s.id">
                <td>{{ s.username }}</td>
                <td>{{ s.name }}</td>
                <td>{{ s.major }}</td>
                <td>{{ s.entryYear }}</td>
                <td>{{ sourceText[s.source] }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <el-empty v-if="!rows.length" description="没有符合条件的学生" />
      </div>
    </div>
  </el-dialog>
</template>
