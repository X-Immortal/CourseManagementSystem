<script setup lang="ts">
import { ElInput, ElInputNumber, ElOption, ElSelect } from 'element-plus';
import type { Grade } from './types';
const grade = defineModel<Grade>({ required: true });
</script>
<template>
  <div class="grade-fields">
    <div class="grade-field">
      <span>分数</span>
      <el-input-number
        :model-value="grade.score ?? undefined"
        :min="0"
        :max="100"
        :precision="2"
        :controls="false"
        placeholder="0–100"
        style="width: 120px"
        @update:model-value="(val: number | undefined) => (grade.score = val ?? null)"
      />
    </div>
    <div class="grade-field">
      <span>等级</span>
      <el-input
        :model-value="grade.gradeLabel ?? ''"
        maxlength="40"
        placeholder="如 良好"
        style="width: 120px"
        @update:model-value="(val: string) => (grade.gradeLabel = val || null)"
      />
    </div>
    <div class="grade-field">
      <span>通过情况</span>
      <el-select v-model="grade.passed" style="width: 120px">
        <el-option :value="true" label="通过" />
        <el-option :value="false" label="未通过" />
      </el-select>
    </div>
  </div>
</template>
<style scoped>
.grade-fields {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.grade-field {
  display: grid;
  gap: 4px;
}
</style>
