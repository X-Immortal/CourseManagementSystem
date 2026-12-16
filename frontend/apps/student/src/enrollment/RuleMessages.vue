<script setup lang="ts">
import { computed } from 'vue';
import { sourceLabel, timeLabelOf, weeksLabel, type Entry } from './types';
const props = defineProps<{ entry: Entry; compact?: boolean }>();
const blocks = computed(() =>
  props.entry.section.source ? props.entry.check.dropBlocks : props.entry.check.addBlocks,
);
const warnings = computed(() =>
  props.compact
    ? props.entry.check.warnings.filter(
        (w) => !(w.kind === 'UNKNOWN_TIME' && w.message.startsWith('正式课表中的')),
      )
    : props.entry.check.warnings,
);
</script>
<template>
  <ul v-if="blocks.length || warnings.length || entry.check.schedule.length" class="rule-messages">
    <li v-for="reason in blocks" :key="reason.kind" class="blocked">
      {{ reason.message }}
    </li>
    <li
      v-for="alert in entry.check.schedule"
      :key="
        [alert.kind, alert.sectionId, alert.weekday, alert.firstPeriod, alert.lastPeriod].join('-')
      "
      :class="alert.kind === 'CONFLICT' ? 'blocked' : 'caution'"
    >
      {{ alert.kind === 'CONFLICT' ? '时间冲突' : '相邻节次跨校区' }} · {{ alert.name }}
      {{ alert.classCode }} 班（{{ sourceLabel[alert.source] }}，{{ alert.campus }}） ·
      {{ timeLabelOf(alert.weekday, alert.firstPeriod, alert.lastPeriod) }} ·
      {{ weeksLabel(alert.weeks) }}
    </li>
    <li v-for="reason in warnings" :key="reason.message" class="caution">
      {{ reason.message }}
    </li>
  </ul>
</template>
