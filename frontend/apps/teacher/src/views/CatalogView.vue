<script setup lang="ts">
import { ElButton, ElEmpty } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import { catalogApi, statusText, timeText } from '../../../../packages/shared/src/teaching/catalog';
import { useTeachingQuery } from '../../../../packages/shared/src/teaching/useTeaching';
import '../../../../packages/shared/src/teaching/TeachingPanel.css';
import TeacherSection from './TeacherSection.vue';
const { api, termId } = usePortal();
const catalog = catalogApi(api);
const {
  data: sections,
  error,
  loading,
  reload,
} = useTeachingQuery(termId, (term) => catalog.sections('teacher', term));
const query = ref('');
const selected = ref<number | null>(null);
const rows = computed(
  () =>
    sections.value?.filter((s) =>
      (s.code + s.name + s.classCode + s.campus).includes(query.value.trim()),
    ) ?? [],
);
watch(termId, () => {
  selected.value = null;
  query.value = '';
});
</script>
<template>
  <section class="teaching-panel">
    <div class="teaching-head"><h2>我的教学班</h2></div>
    <div class="teaching-card teaching-stack">
      <label class="teaching-field"
        >查找教学班<input v-model="query" placeholder="课号、课程名称、班号或校区"
      /></label>
      <div v-if="error" class="teaching-error" role="alert">
        {{ error }} <el-button @click="reload">重试</el-button>
      </div>
      <div v-loading="loading" class="teaching-scroll">
        <table class="teaching-table">
          <thead>
            <tr>
              <th>教学班</th>
              <th>校区</th>
              <th>时间类型</th>
              <th>在册人数</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="s in rows" :key="s.id">
              <td>
                <strong>{{ s.name }}</strong>
                <div class="teaching-caption">{{ s.code }} · {{ s.classCode }} 班</div>
              </td>
              <td>{{ s.campus }}</td>
              <td>{{ timeText[s.timeKind] }}</td>
              <td>{{ s.enrolled }} / {{ s.capacity }}</td>
              <td>{{ statusText[s.status] }}</td>
              <td>
                <el-button link type="primary" @click="selected = s.id">教学内容与名单</el-button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <el-empty v-if="!loading && !rows.length && !error" description="当前条件下没有任课教学班" />
    </div>
    <TeacherSection
      v-if="selected"
      :id="selected"
      :key="selected"
      @close="selected = null"
      @saved="reload"
    />
  </section>
</template>
