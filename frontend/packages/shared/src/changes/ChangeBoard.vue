<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import type { PortalAuthModule } from '../stores/auth';
import {
  compactWeeks,
  kinds,
  period,
  statuses,
  weekdays,
  type Board,
  type Change,
  type ChangeKind,
  type Lesson,
} from './types';

const props = defineProps<{ authModule: PortalAuthModule }>();
const route = useRoute();
const router = useRouter();
const api = props.authModule.apiClient;
const portal = props.authModule.portalDescriptor.key;
const admin = portal === 'admin';
const terms = ref<{ id: number; name: string }[]>([]);
const termId = ref<number>();
const board = ref<Board>({ lessons: [], changes: [] });
const loading = ref(false);
const busy = ref(false);
const error = ref('');
const dialog = ref(false);
const formError = ref('');
const lesson = ref<Lesson>();
const kind = ref<ChangeKind>('CANCEL');
const weeks = ref<number[]>([]);
const day = ref(1);
const first = ref(1);
const last = ref(2);
const room = ref('');
const reason = ref('');
const availableWeeks = computed(() => lesson.value?.weeks.split(',').map(Number) ?? []);
const selectedLabel = computed(() =>
  weeks.value.length ? compactWeeks([...weeks.value].sort((a, b) => a - b).join(',')) : '',
);
const sectionFilter = computed(() => Number(route.query.sectionId) || null);
const lessons = computed(() =>
  board.value.lessons.filter((m) => !sectionFilter.value || m.sectionId === sectionFilter.value),
);
const changes = computed(() =>
  sectionFilter.value
    ? board.value.changes.filter((c) => c.sectionId === sectionFilter.value)
    : board.value.changes,
);
const pending = computed(() => changes.value.filter((x) => x.status === 'PENDING').length);
const issue = (e: unknown) => (e instanceof Error ? e.message : '请求失败，请重试');
let sequence = 0;

async function load() {
  const current = ++sequence;
  loading.value = true;
  error.value = '';
  try {
    if (!terms.value.length)
      terms.value = (await api.get<{ id: number; name: string }[]>('/terms')).data.sort(
        (a, b) => b.id - a.id,
      );
    termId.value =
      terms.value.find((t) => t.id === Number(route.query.termId))?.id ?? terms.value[0]?.id;
    if (termId.value) {
      const response = await api.get<Board>(`/${portal}/changes`, {
        params: { termId: termId.value },
      });
      if (current === sequence) board.value = response.data;
    }
  } catch (e) {
    if (current === sequence) error.value = issue(e);
  } finally {
    if (current === sequence) loading.value = false;
  }
}
onMounted(load);
watch(() => route.query.termId, load);
function open(lessonItem: Lesson) {
  lesson.value = lessonItem;
  kind.value = 'CANCEL';
  weeks.value = [];
  day.value = lessonItem.weekday;
  first.value = lessonItem.firstPeriod;
  last.value = lessonItem.lastPeriod;
  room.value = lessonItem.room;
  reason.value = '';
  formError.value = '';
  dialog.value = true;
}
async function submit() {
  if (!lesson.value || busy.value) return;
  if (!weeks.value.length || !reason.value.trim()) {
    formError.value = '请选择受影响周次并填写原因';
    return;
  }
  if (kind.value !== 'CANCEL' && !room.value.trim()) {
    formError.value = '请填写新教室';
    return;
  }
  if (kind.value === 'MOVE' && last.value < first.value) {
    formError.value = '结束节次须大于或等于开始节次';
    return;
  }
  busy.value = true;
  formError.value = '';
  try {
    await api.post(`/${portal}/changes`, {
      meetingId: lesson.value.meetingId,
      kind: kind.value,
      weeks: weeks.value,
      weekday: day.value,
      firstPeriod: first.value,
      lastPeriod: last.value,
      room: room.value,
      reason: reason.value,
    });
    dialog.value = false;
    ElMessage.success(admin ? '变更已发布' : '已提交，等待教务确认');
    await load();
  } catch (e) {
    formError.value = issue(e);
  } finally {
    busy.value = false;
  }
}
async function decide(item: Change, approve: boolean) {
  if (busy.value) return;
  let note = '';
  try {
    if (approve)
      await ElMessageBox.confirm(
        `发布《${item.courseName}》${item.classCode} 班第 ${compactWeeks(item.weeks)} 周的${kinds[item.kind]}？将更新 ${item.students} 名已选学生的课表。`,
        '确认发布',
        { confirmButtonText: '发布变更', cancelButtonText: '取消' },
      );
    else {
      const reply = await ElMessageBox.prompt('请说明需要任课教师修改的内容。', '退回教学变更', {
        inputValidator: (v) => !!v?.trim() || '请填写退回原因',
        confirmButtonText: '退回教师',
        cancelButtonText: '取消',
      });
      note = reply.value;
    }
  } catch {
    return;
  }
  busy.value = true;
  try {
    await api.post(`/admin/changes/${item.id}/decision`, { approve, note });
    ElMessage.success(approve ? '变更已发布' : '提议已退回');
    await load();
  } catch (e) {
    ElMessage.error(issue(e));
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <section v-loading="loading" class="change-board">
    <header>
      <div>
        <h1>{{ admin ? '教学变更审核' : '教学变更' }}</h1>
        <p>
          {{
            admin
              ? '核对原课时、变更内容与受影响学生后发布。'
              : '选择需要调整的课时，向教务提交停课、调课或教室变更。'
          }}
        </p>
      </div>
      <el-select
        aria-label="学期"
        :model-value="termId"
        @change="(v: number) => router.replace({ query: { ...route.query, termId: v } })"
      >
        <el-option v-for="t in terms" :key="t.id" :label="t.name" :value="t.id" />
      </el-select>
    </header>
    <div v-if="error" role="alert">
      <el-alert type="error" :title="error" :closable="false" /><el-button @click="load"
        >重试</el-button
      >
    </div>
    <template v-else-if="!loading || board.changes.length || board.lessons.length">
      <p v-if="sectionFilter">
        当前教学班 · {{ lessons[0]?.courseName || '无有效固定课时' }}
        <el-button
          link
          type="primary"
          @click="router.replace({ query: { ...route.query, sectionId: undefined } })"
          >查看所有班级</el-button
        >
      </p>
      <section>
        <h2>
          变更记录 <small>{{ pending }} 项待确认</small>
        </h2>
        <p v-if="!changes.length" class="empty">本学期暂无教学变更。</p>
        <article v-for="item in changes" :key="item.id">
          <div>
            <strong>{{ item.courseName }} · {{ item.classCode }} 班</strong>
            <el-tag size="small">{{ statuses[item.status] }}</el-tag>
            <p>
              {{ kinds[item.kind] }} · 第 {{ compactWeeks(item.weeks) }} 周 · {{ item.teacher }} ·
              {{ item.students }} 名已选学生
            </p>
            <p>
              原安排
              {{
                period(
                  item.originalWeekday,
                  item.originalFirstPeriod,
                  item.originalLastPeriod,
                  item.originalRoom,
                )
              }}
            </p>
            <p>
              新安排
              {{
                item.kind === 'CANCEL'
                  ? '该周停课'
                  : period(
                      item.newWeekday!,
                      item.newFirstPeriod!,
                      item.newLastPeriod!,
                      item.newRoom!,
                    )
              }}
            </p>
            <p>原因 {{ item.reason }}</p>
            <p v-if="item.decisionNote">处理意见 {{ item.decisionNote }}</p>
          </div>
          <div v-if="admin && item.status === 'PENDING'">
            <el-button :disabled="busy" @click="decide(item, false)">退回</el-button
            ><el-button type="primary" :disabled="busy" @click="decide(item, true)"
              >确认发布</el-button
            >
          </div>
        </article>
      </section>
      <section>
        <h2>{{ admin ? '已发布课时' : '我的授课安排' }}</h2>
        <p v-if="!lessons.length" class="empty">此学期没有可调整的固定课时。</p>
        <article v-for="item in lessons" :key="item.meetingId + '-' + item.weeks">
          <div>
            <strong>{{ item.courseName }} · {{ item.classCode }} 班</strong>
            <p>
              {{ item.campus }} ·
              {{ period(item.weekday, item.firstPeriod, item.lastPeriod, item.room) }}
            </p>
            <p>第 {{ compactWeeks(item.weeks) }} 周 · {{ item.teacher }}</p>
          </div>
          <el-button @click="open(item)">{{ admin ? '发布变更' : '提出变更' }}</el-button>
        </article>
      </section>
    </template>
    <el-dialog
      v-model="dialog"
      :title="admin ? '发布教学变更' : '提出教学变更'"
      width="min(590px,95vw)"
      destroy-on-close
    >
      <template v-if="lesson">
        <h3>{{ lesson.courseName }} · {{ lesson.classCode }} 班</h3>
        <p>
          原安排 {{ period(lesson.weekday, lesson.firstPeriod, lesson.lastPeriod, lesson.room) }}
        </p>
        <el-form label-position="top">
          <el-form-item label="变更类型"
            ><el-radio-group v-model="kind"
              ><el-radio-button v-for="(label, k) in kinds" :key="k" :value="k">{{
                label
              }}</el-radio-button></el-radio-group
            ></el-form-item
          >
          <el-form-item label="受影响周次"
            ><el-select v-model="weeks" aria-label="受影响周次" multiple placeholder="选择教学周"
              ><el-option
                v-for="w in availableWeeks"
                :key="w"
                :label="'第 ' + w + ' 周'"
                :value="w" /></el-select
          ></el-form-item>
          <el-form-item v-if="kind === 'MOVE'" label="新上课时段"
            ><div class="time-fields">
              <el-select v-model="day" aria-label="新上课星期"
                ><el-option
                  v-for="(d, i) in weekdays"
                  :key="d"
                  :value="i + 1"
                  :label="'星期' + d" /></el-select
              ><el-input-number v-model="first" aria-label="开始节次" :min="1" :max="12" /> 至
              <el-input-number v-model="last" aria-label="结束节次" :min="first" :max="12" /> 节
            </div></el-form-item
          >
          <el-form-item v-if="kind !== 'CANCEL'" label="新教室"
            ><el-input v-model="room"
          /></el-form-item>
          <el-form-item label="变更原因"
            ><el-input v-model="reason" type="textarea" :rows="2"
          /></el-form-item>
        </el-form>
        <p v-if="selectedLabel">
          第 {{ selectedLabel }} 周{{ kinds[kind] }}，发布后更新
          {{ lesson.students }} 名学生的课表。
        </p>
        <el-alert v-if="formError" type="error" :title="formError" :closable="false" />
      </template>
      <template #footer
        ><el-button @click="dialog = false">取消</el-button
        ><el-button type="primary" :loading="busy" @click="submit">{{
          admin ? '确认发布' : '提交教务审核'
        }}</el-button></template
      >
    </el-dialog>
  </section>
</template>
<style scoped>
.change-board {
  max-width: 1120px;
  margin: auto;
  color: #182e47;
}
.change-board header,
.change-board article {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}
.change-board header {
  align-items: flex-start;
}
.change-board header .el-select {
  width: 205px;
}
.change-board h1 {
  font-size: 1.8rem;
  margin: 0;
}
.change-board h2 {
  font-size: 1.2rem;
  margin: 2rem 0 0.6rem;
}
.change-board small {
  font-weight: 400;
  color: #51637b;
  margin-left: 0.6rem;
}
.change-board article {
  background: white;
  padding: 1rem 1.25rem;
  border-bottom: 1px solid #dce4ed;
}
.change-board p {
  color: #52677a;
  line-height: 1.55;
  margin: 0.35rem 0;
}
.change-board .empty {
  padding: 1rem;
  background: white;
}
.time-fields {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.time-fields .el-select {
  width: 90px;
}
.time-fields .el-input-number {
  width: 100px;
}
@media (max-width: 680px) {
  .change-board header,
  .change-board article {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
