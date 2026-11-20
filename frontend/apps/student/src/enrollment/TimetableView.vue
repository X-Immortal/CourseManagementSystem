<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { toApiClientError } from '@cms/shared';
import { studentAuthModule } from '@/router';
import {
  describeNoticeAfter,
  describeNoticeBefore,
  formatDateTime,
  formatWeeks,
  parseWeeks,
  NOTICE_KIND_LABEL,
  SOURCE_LABEL,
  totalCredits,
} from './schedule';
import { useEnrollmentWorkspace } from './useEnrollmentWorkspace';
import type { Entry } from './types';
import OverlayTimetable from './components/OverlayTimetable.vue';
import SectionDetailDrawer from './components/SectionDetailDrawer.vue';
import SectionSchedule from './components/SectionSchedule.vue';
import TermBar from './components/TermBar.vue';
const route = useRoute();
const router = useRouter();
const {
  terms,
  termsError,
  termId,
  termName,
  workspace,
  loading,
  loadError,
  enrolled,
  notices,
  entryById,
  weekCount,
  currentWeek,
  enrollmentWindow,
  loadTerms,
  loadWorkspace,
  selectTerm,
} = useEnrollmentWorkspace();
const api = studentAuthModule.apiClient;
const detail = ref<Entry | null>(null);
const show = ref(false);
const noticeHeading = ref<HTMLElement>();
const events = ref<{ id: number; action: string; detail: string; occurredAt: string }[]>([]);
const eventError = ref('');
const actionError = ref('');
const marking = ref<number | null>(null);
const unread = computed(() => notices.value.filter((n) => n.unread).length);
let sequence = 0;
async function loadEvents() {
  const seq = ++sequence;
  events.value = [];
  eventError.value = '';
  if (!termId.value) return;
  try {
    const res = await api.get('/student/enrollment-events', { params: { termId: termId.value } });
    if (seq === sequence) events.value = res.data;
  } catch (e) {
    if (seq === sequence) eventError.value = toApiClientError(e).message;
  }
}
watch(termId, loadEvents, { immediate: true });
watch(
  () => [route.hash, workspace.value],
  async () => {
    if (route.hash === '#notices' && workspace.value) {
      await nextTick();
      noticeHeading.value?.scrollIntoView();
    }
  },
  { immediate: true },
);
async function read(id: number) {
  marking.value = id;
  actionError.value = '';
  try {
    await api.put('/student/notices/' + id + '/read');
    await loadWorkspace();
  } catch (e) {
    actionError.value = toApiClientError(e).message;
  } finally {
    marking.value = null;
  }
}
function open(id: number) {
  detail.value = entryById.value.get(id) ?? null;
  show.value = Boolean(detail.value);
}
async function reload() {
  if (termsError.value) await loadTerms();
  await Promise.all([loadWorkspace(), loadEvents()]);
}
</script>
<template>
  <div class="student-view">
    <TermBar
      title="我的课表"
      :terms="terms"
      :term-id="termId"
      :term-name="termName"
      :terms-error="termsError"
      :window="enrollmentWindow"
      :checked-at="workspace?.checkedAt ?? null"
      :loading="loading"
      @select="selectTerm"
      @refresh="reload"
    />
    <el-alert v-if="loadError" type="error" :title="loadError" :closable="false"
      ><el-button text @click="reload">重试</el-button></el-alert
    >
    <section class="panel">
      <div class="section-title">
        <h2>正式课表</h2>
        <span>{{ enrolled.length }} 个教学班 · {{ totalCredits(enrolled) }} 学分</span>
      </div>
      <OverlayTimetable
        :enrolled="enrolled"
        :notices="notices"
        :week-count="weekCount"
        :current-week="currentWeek"
        interactive
        @select="open"
      />
    </section>
    <section class="panel">
      <h2>正式已选列表</h2>
      <div v-if="enrolled.length" class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>课程与班号</th>
              <th>教师 / 校区</th>
              <th>上课安排</th>
              <th>来源</th>
              <th>选退</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="entry in enrolled" :key="entry.section.id">
              <td>
                <el-button link type="primary" @click="open(entry.section.id)">{{
                  entry.section.name
                }}</el-button><br /><span class="code"
                  >{{ entry.section.code }} · {{ entry.section.classCode }} 班</span
                >
              </td>
              <td>{{ entry.section.teacher }} · {{ entry.section.campus }}</td>
              <td><SectionSchedule :entry="entry" /></td>
              <td>{{ entry.section.source && SOURCE_LABEL[entry.section.source] }}</td>
              <td>
                <el-button
                  size="small"
                  :disabled="entry.check.dropRestrictions.length > 0"
                  @click="
                    router.push({
                      path: '/workspace',
                      query: { termId, preview: entry.section.id },
                    })
                  "
                  >前往退课</el-button
                ><small
                  v-for="reason in entry.check.dropRestrictions"
                  :key="reason"
                  style="display: block"
                  >{{ reason }}</small
                >
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else-if="!loading && !loadError">本学期暂无正式已选教学班。</p>
    </section>
    <section id="notices" ref="noticeHeading" class="panel">
      <div class="section-title">
        <h2>教学变更</h2>
        <span>{{ unread }} 条未读</span>
      </div>
      <el-alert v-if="actionError" type="error" :title="actionError" />
      <article v-for="n in notices" :key="n.id" class="notice">
        <div class="section-title">
          <strong>{{ n.name }} · {{ NOTICE_KIND_LABEL[n.kind] }}</strong
          ><el-tag v-if="n.unread" size="small">未读</el-tag>
        </div>
        <p>{{ formatWeeks(parseWeeks(n.weeks)) }} · {{ n.reason }}</p>
        <p>{{ describeNoticeBefore(n) }} → {{ describeNoticeAfter(n) }}</p>
        <div class="section-title">
          <small>{{ formatDateTime(n.decidedAt) }} 发布</small
          ><el-button
            v-if="n.unread"
            text
            type="primary"
            :loading="marking === n.id"
            @click="read(n.id)"
            >标为已读</el-button
          >
        </div>
      </article>
      <p v-if="!notices.length && !loading && !loadError">本学期已选教学班暂无发布的变更。</p>
    </section>
    <section class="panel">
      <h2>选退记录</h2>
      <p v-if="eventError">{{ eventError }} <el-button text @click="loadEvents">重试</el-button></p>
      <div v-for="e in events" :key="e.id" class="notice">
        <strong>{{ e.action === 'ENROLL' ? '选入' : '退选' }} · {{ e.detail }}</strong>
        <small>{{ formatDateTime(e.occurredAt) }}</small>
      </div>
      <p v-if="!events.length && !eventError">本学期暂无本人选退操作。</p>
    </section>
    <SectionDetailDrawer v-model="show" :entry="detail" :term-name="termName" />
  </div>
</template>
<style scoped src="./student-view.css"></style>
