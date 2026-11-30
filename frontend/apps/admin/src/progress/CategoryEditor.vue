<script setup lang="ts">
import type { NewCategory, Options } from '@cms/shared/progress';
import { emptyCategory } from './planEditor';
const props = defineProps<{ catalog: Options['courses'] }>();
const model = defineModel<NewCategory>({ required: true });
defineEmits<{ remove: [] }>();
function addCourse() {
  const course = props.catalog.find((c) => !model.value.courses.some((p) => p.courseId === c.id));
  if (course)
    model.value.courses.push({
      courseId: course.id,
      required: false,
      credits: course.credits,
      ruleNote: '按目录学分认定',
    });
}
</script>
<template>
  <fieldset>
    <legend>{{ model.name || '新类别' }}</legend>
    <div class="fields">
      <label>类别名称<input v-model="model.name" required /></label>
      <label
        >最低学分<input v-model.number="model.minCredits" type="number" min="0" step=".01" required
      /></label>
      <label
        >最低门数<input v-model.number="model.minCourses" type="number" min="0" step="1" required
      /></label>
      <label>备注<input v-model="model.notes" /></label>
    </div>
    <div v-for="(c, i) in model.courses" :key="i" class="pool-row">
      <label
        >课程<select
          v-model="c.courseId"
          @change="c.credits = catalog.find((x) => x.id === c.courseId)?.credits ?? 0"
        >
          <option v-for="item in catalog" :key="item.id" :value="item.id">
            {{ item.code }} · {{ item.name }}
          </option>
        </select></label
      >
      <label
        >认定学分<input v-model.number="c.credits" type="number" min="0" step=".01" required
      /></label>
      <label>认定依据<input v-model="c.ruleNote" required /></label>
      <label><input v-model="c.required" type="checkbox" />必选</label>
      <button type="button" @click="model.courses.splice(i, 1)">移出课程池</button>
    </div>
    <div class="tools">
      <button type="button" @click="addCourse">添加课程</button
      ><button type="button" @click="model.children.push(emptyCategory())">添加子类别</button
      ><button type="button" @click="$emit('remove')">移除类别</button>
    </div>
    <CategoryEditor
      v-for="(_, i) in model.children"
      :key="i"
      v-model="model.children[i]!"
      :catalog="catalog"
      @remove="model.children.splice(i, 1)"
    />
  </fieldset>
</template>
<style scoped>
fieldset {
  border: 1px solid var(--cms-border-color);
  padding: 12px;
  margin: 12px 0;
}
.fields,
.pool-row,
.tools {
  display: flex;
  flex-wrap: wrap;
  align-items: end;
  gap: 10px;
}
.pool-row,
.tools {
  margin-top: 12px;
}
label {
  display: grid;
  gap: 3px;
}
label:has(input[type='checkbox']) {
  display: flex;
  align-items: center;
}
input,
select,
button {
  font: inherit;
}
input:not([type='checkbox']),
select {
  max-width: 220px;
  padding: 5px;
  border: 1px solid var(--cms-border-color);
}
input[type='number'] {
  width: 80px;
}
button {
  background: white;
  color: var(--cms-primary);
  border: 1px solid var(--cms-border-color);
  padding: 5px 8px;
  cursor: pointer;
}
</style>
