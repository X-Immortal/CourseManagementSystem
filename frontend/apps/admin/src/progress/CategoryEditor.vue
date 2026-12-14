<script setup lang="ts">
import { ElButton, ElCheckbox, ElInput, ElInputNumber, ElOption, ElSelect } from 'element-plus';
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
      creditOverride: null,
      countsTowardTotal: true,
      ruleNote: '按目录学分认定',
    });
}
</script>
<template>
  <fieldset>
    <legend>{{ model.name || '新类别' }}</legend>
    <div class="fields">
      <div class="field"><span>类别名称</span><el-input v-model="model.name" required /></div>
      <div class="field">
        <span>最低学分</span>
        <el-input-number
          v-model="model.minCredits"
          :min="0"
          :precision="2"
          :controls="false"
          style="width: 110px"
        />
      </div>
      <div class="field">
        <span>最低门数</span>
        <el-input-number
          v-model="model.minCourses"
          :min="0"
          :step="1"
          :precision="0"
          :controls="false"
          style="width: 110px"
        />
      </div>
      <div class="field">
        <span>子路径组合</span>
        <el-select v-model="model.choiceMode" aria-label="子路径组合" style="width: 120px">
          <el-option value="ALL" label="全部满足" />
          <el-option value="CHOOSE_K" label="多选一" />
        </el-select>
      </div>
      <div v-if="model.choiceMode === 'CHOOSE_K'" class="field">
        <span>最少完成子路径数</span>
        <el-input-number
          v-model="model.minSubgroups"
          :min="1"
          :precision="0"
          :controls="false"
          style="width: 100px"
        />
      </div>
      <div class="field">
        <span>要求级别</span>
        <el-select v-model="model.requirementLevel" aria-label="要求级别" style="width: 150px">
          <el-option value="GRADUATION" label="毕业必达" />
          <el-option value="ADVISORY" label="附加参考目标" />
        </el-select>
      </div>
      <div class="field"><span>备注</span><el-input v-model="model.notes" /></div>
    </div>
    <p v-if="model.rules?.length" class="rule-note">
      此节点含 {{ model.rules.length }} 条动态匹配规则，使用下方“结构化导入/导出”维护。
    </p>
    <div v-for="(c, i) in model.courses" :key="i" class="pool-row">
      <div class="field">
        <span>课程</span>
        <el-select v-model="c.courseId" style="width: 240px">
          <el-option
            v-for="item in catalog"
            :key="item.id"
            :value="item.id"
            :label="`${item.code} · ${item.name}`"
          />
        </el-select>
      </div>
      <div class="field">
        <span>认定学分（留空按目录）</span>
        <el-input-number
          v-model="c.creditOverride"
          :min="0"
          :precision="2"
          :controls="false"
          placeholder="按目录学分"
          style="width: 130px"
        />
      </div>
      <div class="field"><span>认定依据</span><el-input v-model="c.ruleNote" /></div>
      <el-checkbox v-model="c.required">必选</el-checkbox>
      <el-checkbox v-model="c.countsTowardTotal">计入毕业总学分</el-checkbox>
      <el-button size="small" @click="model.courses.splice(i, 1)">移出课程池</el-button>
    </div>
    <div class="tools">
      <el-button size="small" @click="addCourse">添加课程</el-button
      ><el-button size="small" @click="model.children.push(emptyCategory())">添加子类别</el-button
      ><el-button size="small" type="danger" plain @click="$emit('remove')">移除类别</el-button>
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
.field {
  display: grid;
  gap: 3px;
}
.rule-note {
  color: var(--cms-text-secondary);
  font-size: 13px;
}
</style>
