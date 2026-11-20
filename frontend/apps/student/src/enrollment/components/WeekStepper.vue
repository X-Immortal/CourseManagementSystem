<script setup lang="ts">
import { computed } from 'vue';

const props = defineProps<{ weekCount: number; currentWeek: number }>();
const week = defineModel<number>({ required: true });

const weeks = computed(() => Array.from({ length: props.weekCount }, (_, index) => index + 1));

function shift(delta: number): void {
  week.value = Math.min(Math.max(week.value + delta, 1), props.weekCount);
}
</script>

<template>
  <div class="ws" role="group" aria-label="选择教学周">
    <el-button size="small" :disabled="week <= 1" aria-label="上一周" @click="shift(-1)"
      >‹</el-button
    >
    <el-select v-model="week" size="small" class="ws-select" aria-label="教学周">
      <el-option
        v-for="item in weeks"
        :key="item"
        :value="item"
        :label="item === currentWeek ? `第 ${item} 周（本周）` : `第 ${item} 周`"
      />
    </el-select>
    <el-button size="small" :disabled="week >= weekCount" aria-label="下一周" @click="shift(1)"
      >›</el-button
    >
    <el-button v-if="week !== currentWeek" size="small" text @click="week = currentWeek"
      >回到本周</el-button
    >
  </div>
</template>

<style scoped>
.ws {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.ws-select {
  width: 128px;
}
</style>
