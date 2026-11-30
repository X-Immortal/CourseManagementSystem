<script setup lang="ts">
import { ElButton, ElTabPane, ElTabs } from 'element-plus';
import { ref } from 'vue';
import { usePortal } from '@cms/shared';
import { progressApi, useProgressQuery } from '@cms/shared/progress';
import ProgramPanel from '../progress/ProgramPanel.vue';
import ResultPanel from '../progress/ResultPanel.vue';
const { api, refreshContext } = usePortal();
const client = progressApi(api);
const { data, error, loading, reload } = useProgressQuery(() => true, client.options);
const active = ref('results');
function changed() {
  reload();
  void refreshContext();
}
</script>
<template>
  <section class="admin-progress">
    <h1>培养与成绩</h1>
    <p v-if="loading">正在读取课程与学生资料…</p>
    <p v-if="error" role="alert">{{ error }} <el-button @click="reload">重试</el-button></p>
    <el-tabs v-if="data" v-model="active"
      ><el-tab-pane label="成绩复核" name="results"><ResultPanel :options="data" /></el-tab-pane>
      <el-tab-pane label="培养方案与绑定" name="program"
        ><ProgramPanel :options="data" @changed="changed" /></el-tab-pane
    ></el-tabs>
  </section>
</template>
<style scoped>
.admin-progress {
  max-width: 1180px;
  margin: auto;
}
</style>
