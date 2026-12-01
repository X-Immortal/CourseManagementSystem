<script setup lang="ts">
import {
  ElButton,
  ElDialog,
  ElInput,
  ElOption,
  ElRadioButton,
  ElRadioGroup,
  ElSelect,
  ElTable,
  ElTableColumn,
} from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  catalogApi,
  meetingText,
  timeText,
  type Content,
  type Student,
} from '@cms/shared/teaching/catalog';
import { useTeachingAction, useTeachingQuery } from '@cms/shared/teaching/useTeaching';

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
        <div class="teaching-field">
          <span>考核说明</span>
          <el-input
            v-model="content.assessment"
            type="textarea"
            :rows="4"
            :readonly="section.status === 'CANCELLED'"
          />
        </div>
        <div class="teaching-field">
          <span>教学大纲</span>
          <el-input
            v-model="content.syllabus"
            type="textarea"
            :rows="4"
            :readonly="section.status === 'CANCELLED'"
          />
        </div>
        <div class="teaching-field">
          <span>教学周历</span>
          <el-input
            v-model="content.calendar"
            type="textarea"
            :rows="4"
            :readonly="section.status === 'CANCELLED'"
          />
        </div>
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
          <div class="teaching-field">
            <span>搜索名单</span>
            <el-input v-model="keyword" clearable placeholder="姓名、学号、专业或年级" />
          </div>
          <div class="teaching-field">
            <span>选课来源</span>
            <el-select v-model="source" style="width: 100%">
              <el-option value="" label="全部来源" />
              <el-option
                v-for="(label, key) in sourceText"
                :key="key"
                :value="key"
                :label="label"
              />
            </el-select>
          </div>
        </div>
        <el-table :data="rows" empty-text="没有符合条件的学生" row-key="id">
          <el-table-column prop="username" label="学号" min-width="110" />
          <el-table-column prop="name" label="姓名" min-width="100" />
          <el-table-column prop="major" label="专业" min-width="140" />
          <el-table-column prop="entryYear" label="入学年级" width="100" />
          <!-- @vue-generic {import('@cms/shared/teaching/catalog').Student} -->
          <el-table-column label="来源" width="90">
            <template #default="{ row }">{{ sourceText[row.source] }}</template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </el-dialog>
</template>
