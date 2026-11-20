<script setup lang="ts">
import { computed } from 'vue';
import SectionSchedule from './SectionSchedule.vue';
import {
  SOURCE_LABEL,
  formatCredits,
  formatDateTime,
  remainingSeats,
  splitWarnings,
  totalCredits,
} from '../schedule';
import type { EnrollmentAction, Entry } from '../types';

const props = defineProps<{
  action: EnrollmentAction;
  entry: Entry | null;
  enrolled: Entry[];
  submitting: boolean;
}>();

const visible = defineModel<boolean>({ required: true });
const emit = defineEmits<{ confirm: [] }>();

const isEnroll = computed(() => props.action === 'enroll');
const title = computed(() => (isEnroll.value ? '确认选入教学班' : '确认退选教学班'));
const warnings = computed(() => splitWarnings(props.entry?.check.warnings ?? []));

const creditsAfter = computed(() => {
  const entry = props.entry;
  if (!entry) return 0;
  const current = totalCredits(props.enrolled);
  const delta = Number(entry.section.credits);
  return isEnroll.value ? current + delta : current - delta;
});
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="title"
    width="min(560px, 94vw)"
    :close-on-click-modal="!submitting"
    :close-on-press-escape="!submitting"
    :show-close="!submitting"
    append-to-body
  >
    <template v-if="entry">
      <dl class="cd">
        <div class="cd-row">
          <dt>教学班</dt>
          <dd>
            <strong>《{{ entry.section.name }}》{{ entry.section.classCode }} 班</strong>
            <span class="cd-sub cms-mono">{{ entry.section.code }}</span>
            <span class="cd-sub">{{ entry.section.teacher }} · {{ entry.section.campus }}</span>
          </dd>
        </div>
        <div class="cd-row">
          <dt>学分</dt>
          <dd class="cms-tabular">
            {{ formatCredits(entry.section.credits) }} 学分，{{
              isEnroll ? '选入' : '退选'
            }}后本学期合计 {{ formatCredits(creditsAfter) }} 学分
          </dd>
        </div>
        <div class="cd-row">
          <dt>上课安排</dt>
          <dd><SectionSchedule :entry="entry" /></dd>
        </div>
        <div class="cd-row">
          <dt>名额</dt>
          <dd class="cms-tabular">
            已选 {{ entry.section.occupied }} / {{ entry.section.capacity }}，
            <template v-if="isEnroll">剩余 {{ remainingSeats(entry) }} 个</template>
            <template v-else>退选后释放 1 个名额</template>
          </dd>
        </div>
        <div v-if="!isEnroll && entry.section.source" class="cd-row">
          <dt>选课来源</dt>
          <dd>{{ SOURCE_LABEL[entry.section.source] }}</dd>
        </div>
        <div v-if="!isEnroll && entry.section.dropDeadline" class="cd-row">
          <dt>退选截止</dt>
          <dd>{{ formatDateTime(entry.section.dropDeadline) }}</dd>
        </div>
      </dl>

      <ul v-if="isEnroll && (warnings.campus.length || warnings.unverified.length)" class="cd-warn">
        <li v-for="item in warnings.unverified" :key="item">
          <span class="cd-warn-tag">未完成校验</span>{{ item }}
        </li>
        <li v-for="item in warnings.campus" :key="item">
          <span class="cd-warn-tag">跨校区</span>{{ item }}
        </li>
      </ul>

      <p class="cd-note">
        <template v-if="isEnroll">
          提交后由服务端按当前名额与规则即时校验，先到先得；成功即占用名额并进入正式课表。
        </template>
        <template v-else>
          退选立即生效并释放名额，其他同学可能随即选入。若要选回，届时须仍在补选期内且有余量。
        </template>
      </p>
    </template>

    <template #footer>
      <el-button :disabled="submitting" @click="visible = false">取消</el-button>
      <el-button
        :type="isEnroll ? 'primary' : 'danger'"
        :loading="submitting"
        @click="emit('confirm')"
        >{{ isEnroll ? '确认选入' : '确认退选' }}</el-button
      >
    </template>
  </el-dialog>
</template>

<style scoped>
.cd {
  margin: 0;
  display: flex;
  flex-direction: column;
  border-top: 1px solid var(--cms-border-color);
}

.cd-row {
  display: grid;
  grid-template-columns: 76px 1fr;
  gap: 12px;
  padding: 8px 0;
  border-bottom: 1px solid #edf1f6;
}

.cd-row dt {
  color: var(--cms-text-muted);
  font-size: 13px;
}

.cd-row dd {
  margin: 0;
  display: flex;
  flex-wrap: wrap;
  column-gap: 8px;
  color: var(--cms-text-primary);
}

.cd-sub {
  color: var(--cms-text-secondary);
  font-size: 13px;
}

.cd-warn {
  margin: 12px 0 0;
  padding: 8px 12px;
  list-style: none;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 4px;
  font-size: 13px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.cd-warn-tag {
  margin-right: 6px;
  padding: 0 4px;
  font-size: 11px;
  color: #92400e;
  background: #fef3c7;
  border-radius: 2px;
}

.cd-note {
  margin: 12px 0 0;
  font-size: 13px;
  color: var(--cms-text-secondary);
}
</style>
