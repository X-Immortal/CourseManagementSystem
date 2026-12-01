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
  ElTable,
  ElTableColumn,
} from 'element-plus';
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
      <el-table
        v-if="!error"
        v-loading="loading"
        :data="rows"
        empty-text="没有符合条件的变更记录"
        row-key="id"
      >
        <el-table-column label="教学班" min-width="160">
          <template #default="{ row }">
            <strong>{{ row.courseName }}</strong>
            <div>{{ row.classCode }} 班 · {{ row.teacher }}</div>
          </template>
        </el-table-column>
        <el-table-column label="变更与周次" min-width="140">
          <template #default="{ row }">
            {{ changeKind[row.kind as ChangeKind] }}
            <div class="teaching-caption">第 {{ weekText(row.weeks) }} 周</div>
          </template>
        </el-table-column>
        <el-table-column label="原安排 → 新安排" min-width="200">
          <template #default="{ row }">
            <div class="teaching-caption">
              原
              {{
                slot(
                  row.originalWeekday,
                  row.originalFirstPeriod,
                  row.originalLastPeriod,
                  row.originalRoom,
                )
              }}
            </div>
            <div>
              → {{ slot(row.newWeekday, row.newFirstPeriod, row.newLastPeriod, row.newRoom) }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="原因" min-width="180">
          <template #default="{ row }">
            {{ row.reason }}
            <div v-if="row.decisionNote" class="teaching-caption">
              审批说明 · {{ row.decisionNote }}
            </div>
          </template>
        </el-table-column>
        <!-- @vue-generic {import('./changes').ChangeItem} -->
        <el-table-column label="审批" min-width="130">
          <template #default="{ row }">
            {{ changeStatus[row.status as ChangeStatus] }}
            <div v-if="admin && row.status === 'PENDING'" class="teaching-actions">
              <el-button link type="primary" @click="openReview(row, true)">批准</el-button
              ><el-button link type="danger" @click="openReview(row, false)">驳回</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <el-dialog
      v-model="editor"
      class="teaching-dialog"
      :title="admin ? '直接发布教学变更' : '申请教学变更'"
    >
      <form class="teaching-stack" @submit.prevent="submit">
        <div class="teaching-field">
          <span>目标课时</span>
          <el-select v-model="selection" placeholder="选择教学班与课时" style="width: 100%">
            <el-option
              v-for="(m, i) in data?.lessons"
              :key="i"
              :value="i"
              :label="`${m.courseName} ${m.classCode} 班 · ${m.teacher} · ${m.campus} · ${meetingText(m)}`"
            />
          </el-select>
        </div>
        <template v-if="lesson"
          ><div>原安排 · {{ meetingText(lesson) }} · 有效名单 {{ lesson.students }} 人</div>
          <fieldset>
            <legend>受影响周次</legend>
            <el-checkbox-group v-model="form.weeks" class="teaching-weeks">
              <el-checkbox v-for="w in lesson.weeks" :key="w" :value="w">第 {{ w }} 周</el-checkbox>
            </el-checkbox-group>
          </fieldset>
          <div class="teaching-form">
            <div class="teaching-field">
              <span>变更类型</span>
              <el-select v-model="form.kind" style="width: 100%">
                <el-option
                  v-for="(label, kind) in changeKind"
                  :key="kind"
                  :value="kind"
                  :label="label"
                />
              </el-select>
            </div>
            <template v-if="form.kind === 'MOVE'"
              ><div class="teaching-field">
                <span>调入星期</span>
                <el-select v-model="form.weekday" style="width: 100%">
                  <el-option v-for="d in 7" :key="d" :value="d" :label="weekday(d)" />
                </el-select>
              </div>
              <div class="teaching-field">
                <span>调入起始节</span>
                <el-input-number
                  v-model="form.firstPeriod"
                  :min="1"
                  :max="12"
                  style="width: 100%"
                />
              </div>
              <div class="teaching-field">
                <span>调入结束节</span>
                <el-input-number
                  v-model="form.lastPeriod"
                  :min="form.firstPeriod"
                  :max="12"
                  style="width: 100%"
                />
              </div>
            </template>
            <div v-if="form.kind !== 'CANCEL'" class="teaching-field">
              <span>新教室</span>
              <el-input v-model.trim="form.room" required />
            </div>
          </div>
          <div class="teaching-field">
            <span>变更原因</span>
            <el-input v-model.trim="form.reason" type="textarea" :rows="3" required />
          </div>
        </template>
        <div v-if="failure" class="teaching-error" role="alert">{{ failure }}</div>
        <div>
          <el-button
            type="primary"
            native-type="submit"
            :loading="busy"
            :disabled="
              !lesson ||
              !form.weeks.length ||
              !form.reason.trim() ||
              (form.kind !== 'CANCEL' && !form.room.trim())
            "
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
        <div class="teaching-field">
          <span>{{ approve ? '审批说明（选填）' : '驳回原因' }}</span>
          <el-input v-model.trim="note" type="textarea" :rows="3" :required="!approve" />
        </div>
        <div v-if="failure" role="alert" class="teaching-error">{{ failure }}</div>
        <div>
          <el-button
            :type="approve ? 'primary' : 'danger'"
            native-type="submit"
            :loading="busy"
            :disabled="!approve && !note.trim()"
            >{{ approve ? '批准并发布' : '确认驳回' }}</el-button
          >
        </div>
      </form>
    </el-dialog>
  </section>
</template>
