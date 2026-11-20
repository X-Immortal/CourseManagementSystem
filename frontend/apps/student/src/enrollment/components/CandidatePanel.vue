<script setup lang="ts">
import { computed } from 'vue';
import OverlayTimetable from './OverlayTimetable.vue';
import SectionSchedule from './SectionSchedule.vue';
import {
  SECTION_STATUS_LABEL,
  SOURCE_LABEL,
  formatCredits,
  formatDateTime,
  formatTimeOfDay,
  formatWeeks,
  isEnrolled,
  isFull,
  remainingSeats,
  splitWarnings,
} from '../schedule';
import type { EnrollmentAction, Entry, Notice } from '../types';
import type { PendingVerification } from '../useEnrollmentWorkspace';

const props = defineProps<{
  entry: Entry;
  enrolled: Entry[];
  entryById: Map<number, Entry>;
  notices: Notice[];
  weekCount: number;
  currentWeek: number;
  submitting?: EnrollmentAction;
  pending?: PendingVerification;
  verifying: boolean;
  compact?: boolean;
}>();

const emit = defineEmits<{
  request: [action: EnrollmentAction];
  detail: [];
  close: [];
  jump: [sectionId: number];
  verify: [item: PendingVerification];
}>();

const section = computed(() => props.entry.section);
const enrolledHere = computed(() => isEnrolled(props.entry));
const warnings = computed(() => splitWarnings(props.entry.check.warnings));
const conflicts = computed(() => props.entry.check.conflicts);

const fixedCount = computed(
  () => props.enrolled.filter((item) => item.section.timeKind === 'FIXED').length,
);
const assignedCount = computed(
  () => props.enrolled.filter((item) => item.section.source === 'ASSIGNED').length,
);

const seatPercent = computed(() =>
  Math.min(100, Math.round((section.value.occupied / Math.max(section.value.capacity, 1)) * 100)),
);

/** 同课程已选的其他班：换班须先退后选。 */
const sameCourseEnrolled = computed(() =>
  props.enrolled.find(
    (item) =>
      item.section.courseId === section.value.courseId && item.section.id !== section.value.id,
  ),
);

const verdict = computed<{ tone: 'conflict' | 'unverified' | 'clear'; text: string }>(() => {
  if (conflicts.value.length > 0)
    return { tone: 'conflict', text: `存在确定冲突 ${conflicts.value.length} 处` };
  if (section.value.timeKind !== 'FIXED' || warnings.value.unverified.length > 0)
    return { tone: 'unverified', text: '存在未知或自由时间安排，未完成自动时间冲突校验' };
  return {
    tone: 'clear',
    text: warnings.value.campus.length
      ? `当前无确定冲突，另有 ${warnings.value.campus.length} 条跨校区提醒`
      : '当前无确定冲突',
  };
});

const blockingReasons = computed(() =>
  enrolledHere.value ? props.entry.check.dropRestrictions : props.entry.check.restrictions,
);

const actionDisabled = computed(
  () => blockingReasons.value.length > 0 || Boolean(props.pending) || Boolean(props.submitting),
);

function conflictPartner(sectionId: number): string {
  const other = props.entryById.get(sectionId);
  return other ? `${other.section.classCode} 班 · ${other.section.campus}` : '';
}

const audience = computed(
  () =>
    [
      section.value.requiredMajor ? `限${section.value.requiredMajor}专业` : '',
      section.value.requiredYear ? `限 ${section.value.requiredYear} 级` : '',
    ]
      .filter(Boolean)
      .join(' · ') || '不限专业与年级',
);
</script>

<template>
  <article
    class="cp"
    :class="{ 'cp--compact': compact }"
    :aria-label="`候选教学班：《${section.name}》${section.classCode} 班`"
    tabindex="-1"
    @keydown.esc.stop="emit('close')"
  >
    <header class="cp-head">
      <div class="cp-flags">
        <span v-if="enrolledHere && section.source" class="cp-flag cp-flag--enrolled"
          >已正式选入 · {{ SOURCE_LABEL[section.source] }}</span
        >
        <span v-else class="cp-flag cp-flag--preview">预览中（未占名额）</span>
        <span v-if="section.status !== 'PUBLISHED'" class="cp-flag">{{
          SECTION_STATUS_LABEL[section.status]
        }}</span>
      </div>
      <el-button size="small" text aria-label="取消预览（Esc）" @click="emit('close')"
        >取消预览</el-button
      >
      <h2 class="cp-title">
        《{{ section.name }}》<span class="cp-class">{{ section.classCode }} 班</span>
      </h2>
      <p class="cp-sub">
        <span class="cms-mono cp-code">{{ section.code }}</span>
        <span>{{ formatCredits(section.credits) }} 学分</span>
        <span>{{ section.category }}</span>
        <span>{{ section.department }}</span>
        <span>{{ section.teacher }}</span>
        <span>{{ section.campus }}校区</span>
      </p>
    </header>

    <div class="cp-grid">
      <section class="cp-sec cp-sec--wide">
        <h3 class="cp-h">完整课时</h3>
        <SectionSchedule :entry="entry" />
      </section>

      <section class="cp-sec">
        <h3 class="cp-h">名额</h3>
        <p class="cp-seats cms-tabular">
          <strong :class="{ 'cp-full': isFull(entry) }">
            {{ isFull(entry) ? '已满' : `余 ${remainingSeats(entry)}` }}
          </strong>
          <span>已选 {{ section.occupied }} / {{ section.capacity }}</span>
        </p>
        <div
          class="cp-bar"
          role="meter"
          :aria-valuenow="section.occupied"
          aria-valuemin="0"
          :aria-valuemax="section.capacity"
          :aria-label="`已选 ${section.occupied} 人，容量 ${section.capacity} 人`"
        >
          <span :style="{ width: `${seatPercent}%` }" :class="{ 'is-full': isFull(entry) }" />
        </div>
      </section>

      <section class="cp-sec">
        <h3 class="cp-h">规则与期限</h3>
        <dl class="cp-rules">
          <div>
            <dt>面向</dt>
            <dd>{{ audience }}</dd>
          </div>
          <div>
            <dt>补选截止</dt>
            <dd>{{ formatDateTime(section.addDeadline ?? section.closes) }}</dd>
          </div>
          <div>
            <dt>退选截止</dt>
            <dd>{{ formatDateTime(section.dropDeadline ?? section.closes) }}</dd>
          </div>
        </dl>
      </section>
    </div>

    <section class="cp-check" :class="`cp-check--${verdict.tone}`" aria-live="polite">
      <h3 class="cp-check-title">
        <span class="cp-verdict">{{ verdict.text }}</span>
      </h3>
      <p class="cp-scope">
        检查范围：本学期正式已选 {{ enrolled.length }} 门（固定课时 {{ fixedCount }} 门，含指选
        {{ assignedCount }} 门），与选课提交使用同一套服务端校验。
      </p>

      <ul v-if="conflicts.length" class="cp-items">
        <li
          v-for="overlap in conflicts"
          :key="`${overlap.sectionId}-${overlap.weekday}-${overlap.firstPeriod}`"
          class="cp-item cp-item--conflict"
        >
          <span class="cp-item-tag">确定冲突</span>
          <span>
            与已选《{{ overlap.course }}》<template v-if="conflictPartner(overlap.sectionId)"
              >（{{ conflictPartner(overlap.sectionId) }}）</template
            ><strong>{{ SOURCE_LABEL[overlap.source] }}</strong>
            在
            <strong>{{
              formatTimeOfDay(overlap.weekday, overlap.firstPeriod, overlap.lastPeriod)
            }}</strong>
            重叠，涉及 <strong>{{ formatWeeks(overlap.weeks) }}</strong>（共
            {{ overlap.weeks.length }} 周）
          </span>
        </li>
      </ul>
      <ul v-if="warnings.unverified.length || warnings.campus.length" class="cp-items">
        <li v-for="item in warnings.unverified" :key="item" class="cp-item cp-item--unverified">
          <span class="cp-item-tag">未完成校验</span><span>{{ item }}</span>
        </li>
        <li v-for="item in warnings.campus" :key="item" class="cp-item cp-item--campus">
          <span class="cp-item-tag">跨校区提醒</span><span>{{ item }}（仅提示，不拦截）</span>
        </li>
      </ul>
    </section>

    <p v-if="sameCourseEnrolled && !enrolledHere" class="cp-switch">
      已选同课程
      {{ sameCourseEnrolled.section.classCode }}
      班。换班需两步：先退选原班，再选入本班；两步之间本班名额可能被他人选走。
      <el-button
        size="small"
        text
        type="primary"
        @click="emit('jump', sameCourseEnrolled.section.id)"
        >查看已选的 {{ sameCourseEnrolled.section.classCode }} 班</el-button
      >
    </p>

    <div v-if="pending" class="cp-pending" role="status">
      <span>
        <strong>结果待核对</strong>：{{
          pending.action === 'enroll' ? '选课' : '退课'
        }}请求未收到明确回执，已暂停再次提交。
      </span>
      <el-button size="small" type="primary" :loading="verifying" @click="emit('verify', pending)"
        >核对正式结果</el-button
      >
    </div>

    <footer class="cp-actions">
      <div class="cp-buttons">
        <el-button
          v-if="!enrolledHere"
          type="primary"
          :disabled="actionDisabled"
          :loading="submitting === 'enroll'"
          @click="emit('request', 'enroll')"
          >选入本班…</el-button
        >
        <el-button
          v-else
          type="danger"
          plain
          :disabled="actionDisabled"
          :loading="submitting === 'drop'"
          @click="emit('request', 'drop')"
          >退选本班…</el-button
        >
        <el-button @click="emit('detail')">课程详情</el-button>
      </div>
      <ul
        v-if="blockingReasons.length"
        class="cp-reasons"
        :aria-label="enrolledHere ? '不可退选原因' : '不可选入原因'"
      >
        <li v-for="reason in blockingReasons" :key="reason">{{ reason }}</li>
      </ul>
    </footer>

    <OverlayTimetable
      :enrolled="enrolled"
      :candidate="entry"
      :notices="notices"
      :week-count="weekCount"
      :current-week="currentWeek"
      :dense="compact"
      interactive
      @select="emit('jump', $event)"
    />
  </article>
</template>

<style scoped>
.cp {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 14px 16px;
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-top: 3px solid var(--cms-primary);
  border-radius: 6px;
}

.cp:focus {
  outline: none;
}

.cp:focus-visible {
  outline: 2px solid var(--cms-focus-ring);
}

.cp-head {
  display: grid;
  grid-template-columns: 1fr auto;
  align-items: center;
  row-gap: 4px;
}

.cp-flags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.cp-flag {
  padding: 1px 6px;
  font-size: 12px;
  border-radius: 2px;
  border: 1px solid var(--cms-border-color);
  color: var(--cms-text-secondary);
}

.cp-flag--preview {
  border: 1px dashed var(--cms-primary);
  color: var(--cms-primary);
  font-weight: 600;
}

.cp-flag--enrolled {
  border-color: #bbf7d0;
  background: #f0fdf4;
  color: #166534;
  font-weight: 600;
}

.cp-title {
  grid-column: 1 / -1;
  margin: 0;
  font-size: 17px;
  font-weight: 600;
}

.cp-class {
  font-size: 14px;
  font-weight: 500;
  color: var(--cms-text-secondary);
}

.cp-sub {
  grid-column: 1 / -1;
  margin: 0;
  display: flex;
  flex-wrap: wrap;
  gap: 2px 10px;
  font-size: 13px;
  color: var(--cms-text-secondary);
}

.cp-code {
  color: var(--cms-text-primary);
  font-weight: 600;
}

.cp-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
}

.cp-sec--wide {
  grid-column: 1 / -1;
}

.cp-h {
  margin: 0 0 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--cms-text-muted);
}

.cp-seats {
  margin: 0 0 4px;
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 13px;
  color: var(--cms-text-secondary);
}

.cp-seats strong {
  font-size: 16px;
  color: var(--cms-text-primary);
}

.cp-full {
  color: #b91c1c !important;
}

.cp-bar {
  height: 6px;
  background: #e8edf3;
  border-radius: 3px;
  overflow: hidden;
}

.cp-bar span {
  display: block;
  height: 100%;
  background: var(--cms-primary);
}

.cp-bar span.is-full {
  background: #b91c1c;
}

.cp-rules {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13px;
}

.cp-rules div {
  display: flex;
  gap: 8px;
}

.cp-rules dt {
  width: 56px;
  flex-shrink: 0;
  color: var(--cms-text-muted);
}

.cp-rules dd {
  margin: 0;
  font-variant-numeric: tabular-nums;
}

.cp-check {
  padding: 10px 12px;
  border: 1px solid;
  border-left-width: 4px;
  border-radius: 4px;
}

.cp-check--conflict {
  border-color: #f3c4c4;
  border-left-color: #c53030;
  background: #fffafa;
}

.cp-check--unverified {
  border-color: #fde68a;
  border-left-color: #b45309;
  background: #fffdf5;
}

.cp-check--clear {
  border-color: #bbf7d0;
  border-left-color: #15803d;
  background: #fbfefc;
}

.cp-check-title {
  margin: 0;
  font-size: 14px;
}

.cp-check--conflict .cp-verdict {
  color: #b91c1c;
}

.cp-check--unverified .cp-verdict {
  color: #92400e;
}

.cp-check--clear .cp-verdict {
  color: #166534;
}

.cp-scope {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--cms-text-muted);
}

.cp-items {
  margin: 8px 0 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}

.cp-item {
  display: flex;
  align-items: baseline;
  gap: 8px;
  line-height: 1.55;
}

.cp-item-tag {
  flex-shrink: 0;
  padding: 0 5px;
  font-size: 11px;
  line-height: 18px;
  border-radius: 2px;
}

.cp-item--conflict .cp-item-tag {
  color: #ffffff;
  background: #c53030;
}

.cp-item--unverified .cp-item-tag {
  color: #92400e;
  background: #fef3c7;
}

.cp-item--campus .cp-item-tag {
  color: #1e40af;
  background: var(--cms-primary-soft);
}

.cp-switch {
  margin: 0;
  padding: 8px 12px;
  font-size: 13px;
  background: var(--cms-bg-subtle);
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  color: var(--cms-text-secondary);
}

.cp-pending {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 12px;
  font-size: 13px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 4px;
}

.cp-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  gap: 8px 14px;
  padding-top: 10px;
  border-top: 1px solid var(--cms-border-color);
}

.cp-buttons {
  display: flex;
  gap: 8px;
}

.cp-buttons :deep(.el-button + .el-button) {
  margin-left: 0;
}

.cp-reasons {
  flex: 1;
  min-width: 200px;
  margin: 0;
  padding: 0 0 0 16px;
  font-size: 12px;
  color: #b91c1c;
  line-height: 1.6;
}

@media (max-width: 560px) {
  .cp-grid {
    grid-template-columns: 1fr;
  }
}
</style>
