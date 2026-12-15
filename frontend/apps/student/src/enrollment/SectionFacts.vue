<script setup lang="ts">
import { scheduleOf, sourceLabel, stamp, type Attribution, type Entry } from './types';
import RuleMessages from './RuleMessages.vue';
defineProps<{ entry: Entry; termName?: string; full?: boolean }>();
function source(a: Attribution) {
  return a.matchSource === 'POOL' ? '课程池' : a.matchSource === 'RULE' ? '匹配规则' : '人工认定';
}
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
    <dt>培养归属</dt>
    <dd v-if="!entry.attributions?.length">未匹配当前培养方案</dd>
    <dd v-for="(a, i) in entry.attributions ?? []" :key="i">
      {{ a.categoryPath }} · {{ source(a) }} · 认定 {{ a.recognizedCredits ?? '—' }} 学分
      <template v-if="!a.countsTowardTotal"> · 仅满足条件，不额外加分</template>
      <template v-if="a.ruleNote"> · {{ a.ruleNote }}</template>
    </dd>
    <template v-if="entry.priorStudies?.length">
      <dt>既往已确认修读</dt>
      <dd v-for="(p, i) in entry.priorStudies" :key="i">
        {{ p.termName }} · {{ p.passed ? '已通过（再次通过不计总学分）' : '未通过' }}
      </dd>
    </template>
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
