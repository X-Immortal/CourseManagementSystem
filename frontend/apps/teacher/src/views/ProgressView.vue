<script setup lang="ts">
import {
  ElButton,
  ElDialog,
  ElInput,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
} from 'element-plus';
import { GradeEditor, gradeText, statusLabels } from '@cms/shared/progress';
import { useGradeRoster } from '../progress/useGradeRoster';
const {
  sections,
  selected,
  roster,
  keyword,
  students,
  editing,
  grade,
  edit,
  save,
  busy,
  error,
  message,
} = useGradeRoster();
</script>
<template>
  <section class="results-page">
    <h1>任课成绩</h1>
    <p v-if="sections.loading.value">正在读取本学期教学班…</p>
    <p v-if="sections.error.value" role="alert">
      {{ sections.error.value }} <el-button @click="sections.reload">重试</el-button>
    </p>
    <p v-if="sections.data.value && !sections.data.value.length">
      本学期没有可录入成绩的任课班级。
    </p>
    <template v-if="sections.data.value?.length">
      <div class="toolbar">
        <div class="field">
          <span>教学班</span>
          <el-select v-model="selected" aria-label="教学班" style="width: 280px">
            <el-option
              v-for="s in sections.data.value"
              :key="s.id"
              :value="s.id"
              :label="`${s.code} · ${s.name} · ${s.classCode} 班`"
            />
          </el-select>
        </div>
        <div class="field">
          <span>筛选名单</span>
          <el-input v-model="keyword" clearable placeholder="姓名或学号" style="width: 220px" />
        </div>
      </div>
      <p v-if="message" role="status">{{ message }}</p>
      <p v-if="roster.loading.value">正在读取名单…</p>
      <p v-if="roster.error.value" role="alert">
        {{ roster.error.value }} <el-button @click="roster.reload">重试</el-button>
      </p>
      <el-table v-if="roster.data.value" :data="students" empty-text="没有符合条件的学生">
        <el-table-column label="学生" min-width="140"
          ><template #default="{ row }"
            ><strong>{{ row.studentName }}</strong> · {{ row.username }}</template
          ></el-table-column
        >
        <el-table-column label="考核结果" min-width="130"
          ><template #default="{ row }">{{
            gradeText(row.score, row.gradeLabel, row.passed)
          }}</template></el-table-column
        >
        <el-table-column label="复核状态" min-width="120"
          ><template #default="{ row }"
            >{{ row.status ? statusLabels[row.status as keyof typeof statusLabels] : '待录入' }}
            <p v-if="row.reviewNote">{{ row.reviewNote }}</p></template
          ></el-table-column
        >
        <!-- @vue-generic {import('@cms/shared/progress').Roster} -->
        <el-table-column label="操作" width="100"
          ><template #default="{ row }"
            ><el-button
              v-if="!row.status || ['DRAFT', 'RETURNED'].includes(row.status)"
              @click="edit(row)"
              >录入</el-button
            ></template
          ></el-table-column
        >
      </el-table>
    </template>
    <el-dialog
      :model-value="!!editing"
      :title="'录入成绩 · ' + (editing?.studentName || '')"
      width="min(520px,94vw)"
      @close="editing = null"
    >
      <p>填写分数或等级，并核对通过情况。</p>
      <GradeEditor v-model="grade" />
      <p v-if="error" role="alert">{{ error }}</p>
      <template #footer
        ><el-button :disabled="busy" @click="save(false)">暂存</el-button
        ><el-button type="primary" :disabled="busy" @click="save(true)"
          >提交复核</el-button
        ></template
      >
    </el-dialog>
  </section>
</template>
<style scoped>
.results-page {
  max-width: 1100px;
  margin: auto;
}
.toolbar {
  display: flex;
  gap: 20px;
  flex-wrap: wrap;
  align-items: end;
  margin: 18px 0;
}
.field {
  display: grid;
  gap: 4px;
}
</style>
