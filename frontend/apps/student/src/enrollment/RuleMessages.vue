<script setup lang="ts">
import { sourceLabel, timeLabelOf, weeksLabel, type Entry } from './types';
defineProps<{ entry: Entry }>();
</script>
<template>
  <ul
    v-if="
      (entry.section.source ? entry.check.dropBlocks : entry.check.addBlocks).length ||
      entry.check.warnings.length ||
      entry.check.schedule.length
    "
    class="rule-messages"
  >
    <li
      v-for="reason in entry.section.source ? entry.check.dropBlocks : entry.check.addBlocks"
      :key="reason.kind"
      class="blocked"
    >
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
    <li v-for="reason in entry.check.warnings" :key="reason.message" class="caution">
      {{ reason.message }}
    </li>
  </ul>
</template>
