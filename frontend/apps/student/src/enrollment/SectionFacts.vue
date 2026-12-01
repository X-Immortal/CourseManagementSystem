<script setup lang="ts">
import { scheduleOf, sourceLabel, stamp, type Entry } from './types';
import RuleMessages from './RuleMessages.vue';
defineProps<{ entry: Entry; termName?: string; full?: boolean }>();
</script>
<template>
  <p class="en-kicker">
    {{ entry.section.code }} · {{ entry.section.classCode }} 班 · {{ termName }}
  </p>
  <h3>{{ entry.section.name }}</h3>
  <dl class="en-facts">
    <dt>教学班</dt>
    <dd>
      {{ entry.section.teacher }} · {{ entry.section.campus }} · {{ entry.section.credits }} 学分
    </dd>
    <dt>余量</dt>
    <dd>
      {{ entry.section.capacity - entry.section.occupied }} 席（已选 {{ entry.section.occupied }} /
      {{ entry.section.capacity }}）
    </dd>
    <dt>上课安排</dt>
    <dd>{{ scheduleOf(entry) }}</dd>
    <dt>选课状态</dt>
    <dd>{{ entry.section.source ? '已选 · ' + sourceLabel[entry.section.source] : '未选' }}</dd>
    <dt>考核方式</dt>
    <dd>{{ entry.section.assessment || '待发布' }}</dd>
    <template v-if="full">
      <dt>开课单位</dt>
      <dd>{{ entry.section.department }} · {{ entry.section.category }}</dd>
      <dt>适用人群</dt>
      <dd>
        {{ entry.section.requiredMajor || '不限专业' }} ·
        {{ entry.section.requiredYear ? entry.section.requiredYear + ' 级' : '不限年级' }}
      </dd>
      <dt>选课窗口</dt>
      <dd>{{ stamp(entry.section.opens) }} 至 {{ stamp(entry.section.closes) }}</dd>
      <dt>补选截止</dt>
      <dd>{{ stamp(entry.section.addDeadline || entry.section.closes) }}</dd>
      <dt>退选截止</dt>
      <dd>{{ stamp(entry.section.dropDeadline || entry.section.closes) }}</dd>
      <dt>课程介绍</dt>
      <dd>{{ entry.section.description || '待发布' }}</dd>
      <dt>课程大纲</dt>
      <dd>{{ entry.section.syllabus || '待发布' }}</dd>
      <dt>教学周历</dt>
      <dd>{{ entry.section.calendar || '待发布' }}</dd>
      <dt>内容更新</dt>
      <dd>{{ stamp(entry.section.contentUpdatedAt) }}</dd>
    </template>
  </dl>
  <RuleMessages :entry="entry" />
  <p
    v-if="!entry.check.schedule.some((a) => a.kind === 'CONFLICT') && !entry.check.warnings.length"
    class="en-muted"
  >
    与当前正式课表无时间冲突。
  </p>
</template>
