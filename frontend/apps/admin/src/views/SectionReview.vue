<script setup lang="ts">
import { ElButton, ElDialog, ElInput } from 'element-plus';
import { computed, ref } from 'vue';
import { usePortal } from '@cms/shared';
import { catalogApi, meetingText, timeText, type Section } from '@cms/shared/teaching/catalog';
import { useTeachingAction, useTeachingQuery } from '@cms/shared/teaching/useTeaching';

const props = defineProps<{ section: Section; mode: 'preview' | 'close' | 'cancel' }>();
const emit = defineEmits<{ saved: []; close: [] }>();
const api = catalogApi(usePortal().api);
const {
  data: p,
  error,
  reload,
} = useTeachingQuery(
  computed(() => props.section.id),
  api.preview,
);
const { busy, failure, run } = useTeachingAction();
const reason = ref('');
function apply() {
  void run(
    async () => {
      const action = props.mode === 'preview' ? 'publish' : props.mode;
      await api.transition(props.section.id, action, reason.value.trim());
      emit('saved');
    },
    props.mode === 'preview'
      ? '教学班已发布'
      : props.mode === 'close'
        ? '已结束选课'
        : '教学班已停开',
  );
}
</script>
<template>
  <el-dialog
    :model-value="true"
    class="teaching-dialog"
    :title="mode === 'preview' ? '教学班详情' : mode === 'close' ? '结束选课' : '停开教学班'"
    @close="emit('close')"
  >
    <div v-if="error" role="alert" class="teaching-error">
      {{ error }} <el-button @click="reload">重试</el-button>
    </div>
    <div v-if="p" class="teaching-stack">
      <h3>
        {{ p.details.section.code }} · {{ p.details.section.name }} ·
        {{ p.details.section.classCode }} 班
      </h3>
      <div class="teaching-caption">
        {{ p.details.section.termName }} · {{ p.details.section.credits }} 学分 ·
        {{ p.details.section.campus }} ·
        {{ p.details.section.teacher }}
      </div>
      <div v-if="mode === 'preview'" class="teaching-stack">
        <p>
          {{ p.details.section.department }} / {{ p.details.section.category }} · 已选
          {{ p.details.section.enrolled }} / {{ p.details.section.capacity }} 人
        </p>
        <div v-if="p.details.section.description">{{ p.details.section.description }}</div>
        <strong>{{ timeText[p.details.section.timeKind] }}</strong>
        <div v-for="(m, i) in p.details.effective" :key="i">{{ meetingText(m) }}</div>
        <p>
          面向 {{ p.details.section.requiredMajor || '全部专业' }} ·
          {{ p.details.section.requiredYear ? p.details.section.requiredYear + ' 级' : '全部年级' }}
        </p>
        <div
          v-if="
            p.details.section.assessment || p.details.section.syllabus || p.details.section.calendar
          "
        >
          <template v-if="p.details.section.assessment">
            <strong>考核说明</strong>
            <p>{{ p.details.section.assessment }}</p>
          </template>
          <template v-if="p.details.section.syllabus">
            <strong>教学大纲</strong>
            <p>{{ p.details.section.syllabus }}</p>
          </template>
          <template v-if="p.details.section.calendar">
            <strong>教学周历</strong>
            <p>{{ p.details.section.calendar }}</p>
          </template>
        </div>
      </div>
      <p v-else-if="mode === 'close'">
        当前已选 {{ p.details.section.enrolled }} 人。结束选课后保留名单、课表与教室占用。
      </p>
      <form v-else @submit.prevent="apply">
        <p>
          停开将撤销本班
          {{ p.details.section.enrolled }} 人的有效选课。原选课记录和停开原因可在操作记录中核对。
        </p>
        <div class="teaching-field">
          <span>停开原因</span>
          <el-input v-model.trim="reason" type="textarea" :rows="3" required />
        </div>
      </form>
      <p v-if="failure" role="alert" class="teaching-error">{{ failure }}</p>
      <div
        v-if="mode !== 'preview' || p.details.section.status === 'DRAFT'"
        class="teaching-actions"
      >
        <el-button
          :type="mode === 'cancel' ? 'danger' : 'primary'"
          :loading="busy"
          :disabled="mode === 'cancel' && !reason.trim()"
          @click="apply"
        >
          {{ mode === 'preview' ? '确认发布' : mode === 'close' ? '确认结束选课' : '确认停开' }}
        </el-button>
      </div>
    </div>
  </el-dialog>
</template>
