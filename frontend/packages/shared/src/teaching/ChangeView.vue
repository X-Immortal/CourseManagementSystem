<script setup lang="ts">
import { ElButton, ElDialog, ElEmpty, ElOption, ElSelect } from 'element-plus';
import { computed, reactive, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  changeApi,
  changeKind,
  changeStatus,
  type ChangeItem,
  type ChangeKind,
  type ChangeStatus,
} from './changes';
import { meetingText, weekday, weekText } from './catalog';
import { useTeachingAction, useTeachingQuery } from './useTeaching';
import './TeachingPanel.css';

const portal = usePortal();
const admin = portal.role === 'admin';
const api = changeApi(portal.api, admin ? 'admin' : 'teacher');
const { data, error, loading, reload } = useTeachingQuery(portal.termId, api.board);
const { busy, failure, run } = useTeachingAction();
const editor = ref(false);
const selection = ref<number | null>(null);
const lesson = computed(() =>
  selection.value === null ? undefined : data.value?.lessons[selection.value],
);
const form = reactive({
  weeks: [] as number[],
  kind: 'CANCEL' as ChangeKind,
  weekday: 1,
  firstPeriod: 1,
  lastPeriod: 2,
  room: '',
  reason: '',
});
const review = ref<ChangeItem | null>(null);
const approve = ref(true);
const note = ref('');
const filter = ref<ChangeStatus | ''>('');
const rows = computed(
  () => data.value?.changes.filter((c) => !filter.value || c.status === filter.value) ?? [],
);
watch(portal.termId, () => {
  editor.value = false;
  review.value = null;
  selection.value = null;
});
watch(lesson, (m) => {
  form.weeks = [];
  if (m) {
    form.weekday = m.weekday;
    form.firstPeriod = m.firstPeriod;
    form.lastPeriod = m.lastPeriod;
    form.room = m.room;
  }
});
function openForm() {
  selection.value = null;
  form.kind = 'CANCEL';
  form.weeks = [];
  form.reason = '';
  failure.value = '';
  editor.value = true;
}
function submit() {
  const m = lesson.value;
  if (!m) return;
  void run(
    async () => {
      await api.submit({ ...form, meetingId: m.meetingId });
      editor.value = false;
      await reload();
    },
    admin ? '教学变更已发布' : '变更申请已提交',
  );
}
function openReview(c: ChangeItem, accepted: boolean) {
  review.value = c;
  approve.value = accepted;
  note.value = '';
  failure.value = '';
}
function decide() {
  const item = review.value;
  if (!item) return;
  void run(
    async () => {
      await api.review(item.id, approve.value, note.value);
      review.value = null;
      await reload();
    },
    approve.value ? '已批准并发布变更' : '已驳回申请',
  );
}
function slot(d: number | null, first: number | null, last: number | null, room: string | null) {
  return d ? weekday(d) + ' 第' + first + '–' + last + '节 · ' + room : '本次停课';
}
</script>
<template>
  <section class="teaching-panel">
    <div class="teaching-head">
      <h2>{{ admin ? '教学变更审批' : '教学变更' }}</h2>
      <el-button type="primary" :disabled="!data?.lessons.length" @click="openForm">{{
        admin ? '直接发布变更' : '申请教学变更'
      }}</el-button>
    </div>
    <div class="teaching-card teaching-stack">
      <div class="teaching-head">
        <h3>变更记录</h3>
        <el-select v-model="filter" aria-label="筛选审批状态" style="width: 140px">
          <el-option value="" label="全部状态" /><el-option
            v-for="(label, status) in changeStatus"
            :key="status"
            :value="status"
            :label="label"
        /></el-select>
      </div>
      <div v-if="error" role="alert" class="teaching-error">
        {{ error }} <el-button @click="reload">重试</el-button>
      </div>
      <div v-loading="loading" class="teaching-scroll">
        <table class="teaching-table">
          <thead>
            <tr>
              <th>教学班</th>
              <th>变更与周次</th>
              <th>原安排 → 新安排</th>
              <th>原因</th>
              <th>审批</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="c in rows" :key="c.id">
              <td>
                <strong>{{ c.courseName }}</strong>
                <div>{{ c.classCode }} 班 · {{ c.teacher }}</div>
              </td>
              <td>
                {{ changeKind[c.kind] }}
                <div class="teaching-caption">第 {{ weekText(c.weeks) }} 周</div>
              </td>
              <td>
                <div class="teaching-caption">
                  原
                  {{
                    slot(
                      c.originalWeekday,
                      c.originalFirstPeriod,
                      c.originalLastPeriod,
                      c.originalRoom,
                    )
                  }}
                </div>
                <div>→ {{ slot(c.newWeekday, c.newFirstPeriod, c.newLastPeriod, c.newRoom) }}</div>
              </td>
              <td>
                {{ c.reason }}
                <div v-if="c.decisionNote" class="teaching-caption">
                  审批说明 · {{ c.decisionNote }}
                </div>
              </td>
              <td>
                {{ changeStatus[c.status] }}
                <div v-if="admin && c.status === 'PENDING'" class="teaching-actions">
                  <el-button link type="primary" @click="openReview(c, true)">批准</el-button
                  ><el-button link type="danger" @click="openReview(c, false)">驳回</el-button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <el-empty v-if="!loading && !error && !rows.length" description="没有符合条件的变更记录" />
    </div>
    <el-dialog
      v-model="editor"
      class="teaching-dialog"
      :title="admin ? '直接发布教学变更' : '申请教学变更'"
    >
      <form class="teaching-stack" @submit.prevent="submit">
        <label class="teaching-field"
          >目标课时<select v-model="selection" required>
            <option :value="null" disabled>选择教学班与课时</option>
            <option v-for="(m, i) in data?.lessons" :key="i" :value="i">
              {{ m.courseName }} {{ m.classCode }} 班 · {{ m.teacher }} · {{ m.campus }} ·
              {{ meetingText(m) }}
            </option>
          </select></label
        >
        <template v-if="lesson"
          ><div>原安排 · {{ meetingText(lesson) }} · 有效名单 {{ lesson.students }} 人</div>
          <fieldset>
            <legend>受影响周次</legend>
            <div class="teaching-weeks">
              <label v-for="w in lesson.weeks" :key="w"
                ><input v-model="form.weeks" type="checkbox" :value="w" />第 {{ w }} 周</label
              >
            </div>
          </fieldset>
          <div class="teaching-form">
            <label
              >变更类型<select v-model="form.kind">
                <option v-for="(label, kind) in changeKind" :key="kind" :value="kind">
                  {{ label }}
                </option>
              </select></label
            >
            <template v-if="form.kind === 'MOVE'"
              ><label
                >调入星期<select v-model="form.weekday">
                  <option v-for="d in 7" :key="d" :value="d">{{ weekday(d) }}</option>
                </select></label
              >
              <label
                >调入起始节<input
                  v-model.number="form.firstPeriod"
                  type="number"
                  min="1"
                  max="12"
                  required
              /></label>
              <label
                >调入结束节<input
                  v-model.number="form.lastPeriod"
                  type="number"
                  :min="form.firstPeriod"
                  max="12"
                  required /></label
            ></template>
            <label v-if="form.kind !== 'CANCEL'"
              >新教室<input v-model.trim="form.room" required
            /></label>
          </div>
          <label class="teaching-field"
            >变更原因<textarea v-model.trim="form.reason" required />
          </label>
        </template>
        <div v-if="failure" class="teaching-error" role="alert">{{ failure }}</div>
        <div>
          <el-button
            type="primary"
            native-type="submit"
            :loading="busy"
            :disabled="!lesson || !form.weeks.length"
            >{{ admin ? '确认发布' : '提交申请' }}</el-button
          >
        </div>
      </form>
    </el-dialog>
    <el-dialog
      :model-value="!!review"
      class="teaching-dialog"
      :title="approve ? '批准并发布变更' : '驳回变更申请'"
      @close="review = null"
    >
      <form v-if="review" class="teaching-stack" @submit.prevent="decide">
        <strong
          >{{ review.courseName }} · {{ review.classCode }} 班 · 第 {{ weekText(review.weeks) }} 周
          · {{ changeKind[review.kind] }}</strong
        >
        <div>
          {{
            slot(
              review.originalWeekday,
              review.originalFirstPeriod,
              review.originalLastPeriod,
              review.originalRoom,
            )
          }}
          →
          {{ slot(review.newWeekday, review.newFirstPeriod, review.newLastPeriod, review.newRoom) }}
        </div>
        <label class="teaching-field"
          >{{ approve ? '审批说明（选填）' : '驳回原因'
          }}<textarea v-model.trim="note" :required="!approve" />
        </label>
        <div v-if="failure" role="alert" class="teaching-error">{{ failure }}</div>
        <div>
          <el-button :type="approve ? 'primary' : 'danger'" native-type="submit" :loading="busy">{{
            approve ? '批准并发布' : '确认驳回'
          }}</el-button>
        </div>
      </form>
    </el-dialog>
  </section>
</template>
