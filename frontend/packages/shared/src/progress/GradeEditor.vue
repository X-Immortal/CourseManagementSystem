<script setup lang="ts">
import type { Grade } from './types';
const grade = defineModel<Grade>({ required: true });
</script>
<template>
  <div class="grade-fields">
    <label
      >分数<input
        v-model.number="grade.score"
        type="number"
        min="0"
        max="100"
        step=".01"
        placeholder="0–100"
        @change="
          grade.score = grade.score === null || typeof grade.score !== 'number' ? null : grade.score
        "
    /></label>
    <label>等级<input v-model="grade.gradeLabel" maxlength="40" placeholder="如 良好" /></label>
    <label
      >通过情况<select v-model="grade.passed">
        <option :value="true">通过</option>
        <option :value="false">未通过</option>
      </select></label
    >
  </div>
</template>
<style scoped>
.grade-fields {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.grade-fields label {
  display: grid;
  gap: 4px;
}
.grade-fields input,
.grade-fields select {
  width: 110px;
  padding: 7px;
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  font: inherit;
}
</style>
