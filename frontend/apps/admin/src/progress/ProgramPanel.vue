<script setup lang="ts">
import { ElButton, ElDialog, ElInput, ElInputNumber, ElOption, ElSelect } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import {
  progressApi,
  useProgressQuery,
  useProgressAction,
  type Options,
  type NewVersion,
} from '@cms/shared/progress';
import CategoryEditor from './CategoryEditor.vue';
import { emptyCategory, versionDraft } from './planEditor';
const props = defineProps<{ options: Options }>();
const emit = defineEmits<{ changed: [] }>();
const client = progressApi(usePortal().api);
const version = ref<number | null>(null);
watch(
  () => props.options.versions,
  (list) => {
    if (!list.some((v) => v.id === version.value)) version.value = list[0]?.id ?? null;
  },
  { immediate: true },
);
const { data: plan, reload, loading, error: readError } = useProgressQuery(version, client.plan);
const { perform, error, busy, message } = useProgressAction();
const draft = ref<NewVersion | null>(null);
const jsonOpen = ref(false);
const jsonText = ref('');
const student = ref<number | null>(null);
const bound = computed(() => props.options.students.find((s) => s.id === student.value)?.versionId);
async function publish() {
  const value = draft.value;
  if (!value) return;
  if (
    await perform('新版本已发布。', async () => {
      version.value = await client.publish(value);
    })
  ) {
    draft.value = null;
    emit('changed');
  }
}
async function bind() {
  const s = student.value,
    v = version.value;
  if (s && v && (await perform('学生的适用版本已更新。', () => client.bind(s, v)))) emit('changed');
}
function exportJson() {
  if (!plan.value) return;
  jsonText.value = JSON.stringify(versionDraft(plan.value), null, 2);
  jsonOpen.value = true;
}
async function publishJson() {
  let value: NewVersion;
  try {
    value = JSON.parse(jsonText.value) as NewVersion;
  } catch {
    error.value = 'JSON 格式不正确，请检查后重试。';
    return;
  }
  if (
    await perform('结构化方案已发布。', async () => {
      version.value = await client.publish(value);
    })
  ) {
    jsonOpen.value = false;
    emit('changed');
  }
}
</script>
<template>
  <section>
    <div class="line">
      <div class="field">
        <span>方案版本</span>
        <el-select v-model="version" aria-label="方案版本" style="width: 260px">
          <el-option
            v-for="v in options.versions"
            :key="v.id"
            :value="v.id"
            :label="`${v.code} · ${v.name}`"
          />
        </el-select>
      </div>
      <el-button @click="draft = versionDraft(null)">新建方案</el-button
      ><el-button :disabled="!plan" @click="draft = versionDraft(plan)">修订为新版本</el-button>
      <el-button :disabled="!plan" @click="exportJson">结构化导入 / 导出</el-button>
    </div>
    <p v-if="loading">正在读取版本…</p>
    <p v-if="readError">{{ readError }} <el-button @click="reload">重试</el-button></p>
    <template v-if="plan"
      ><h3>{{ plan.version.name }} · {{ plan.version.code }}</h3>
      <p>
        {{ plan.version.entryYear }} 级 {{ plan.version.major }} · {{ plan.version.studyType }} ·
        最低 {{ plan.version.minCredits }} 学分
      </p>
      <p>{{ plan.version.notes }}</p>
      <details v-for="c in plan.categories" :key="c.id">
        <summary>
          {{ c.path }} · 最低 {{ c.minCredits }} 学分 / {{ c.minCourses }} 门
          <template v-if="c.choiceMode === 'CHOOSE_K'">
            · {{ c.minSubgroups }} 条子路径满足即可</template
          >
          <template v-if="c.requirementLevel === 'ADVISORY'">
            · 附加参考目标（不参与毕业达标）</template
          >
        </summary>
        <p>{{ c.notes }}</p>
        <p v-for="p in plan.pool.filter((p) => p.categoryId === c.id)" :key="p.courseId">
          {{ p.code }} {{ p.name }} · {{ p.required ? '必选' : '可选' }} ·
          {{ p.creditOverride ?? p.catalogCredits }} 学分 ·
          {{ p.ruleNote }}
        </p>
        <p v-for="r in plan.rules.filter((x) => x.categoryId === c.id)" :key="r.id">
          自动匹配规则：{{ r.department ? `开课单位 ${r.department}` : '' }}
          {{ r.courseCategory ? `课程类别 ${r.courseCategory}` : '' }}
          {{ r.excludeDepartment ? `排除 ${r.excludeDepartment}` : '' }}
          {{ r.courseGroupId ? `课程包 #${r.courseGroupId}` : '' }}
          {{ r.creditOverride != null ? ` · 认定 ${r.creditOverride} 学分` : '' }}
          {{ r.maxCourses ? ` · 最多 ${r.maxCourses} 门` : '' }}
          {{ r.maxCredits != null ? ` · 最多 ${r.maxCredits} 学分` : '' }}
          {{ r.countsTowardTotal ? '' : ' · 仅满足条件不额外加分' }} · {{ r.ruleNote }}
        </p>
      </details>
      <h3>学生适用版本</h3>
      <div class="line">
        <div class="field">
          <span>学生</span>
          <el-select
            v-model="student"
            aria-label="学生"
            placeholder="选择学生"
            clearable
            style="width: 240px"
          >
            <el-option
              v-for="s in options.students"
              :key="s.id"
              :value="s.id"
              :label="`${s.username} · ${s.displayName}`"
            />
          </el-select>
        </div>
        <span v-if="student"
          >当前 {{ options.versions.find((v) => v.id === bound)?.code || '未配置' }}</span
        >
        <el-button :disabled="busy || !student || bound === version" @click="bind"
          >绑定到 {{ plan.version.code }}</el-button
        >
      </div>
    </template>
    <p v-if="message" role="status">{{ message }}</p>
    <p v-if="error && !draft" role="alert">{{ error }}</p>
    <el-dialog
      :model-value="!!draft"
      title="发布培养方案版本"
      width="min(980px,96vw)"
      :close-on-click-modal="false"
      @close="draft = null"
    >
      <form v-if="draft" @submit.prevent="publish">
        <div class="fields">
          <div class="field">
            <span>独立版本编号</span><el-input v-model="draft.code" required />
          </div>
          <div class="field"><span>方案名称</span><el-input v-model="draft.name" required /></div>
          <div class="field"><span>专业</span><el-input v-model="draft.major" required /></div>
          <div class="field">
            <span>入学年级</span>
            <el-input-number
              v-model="draft.entryYear"
              :min="1900"
              :max="2200"
              :controls="false"
              style="width: 140px"
            />
          </div>
          <div class="field">
            <span>修读类型</span><el-input v-model="draft.studyType" required />
          </div>
          <div class="field">
            <span>总最低学分</span>
            <el-input-number
              v-model="draft.minCredits"
              :min="0"
              :precision="2"
              :controls="false"
              style="width: 140px"
            />
          </div>
          <div class="field"><span>方案说明</span><el-input v-model="draft.notes" /></div>
        </div>
        <CategoryEditor
          v-for="(_, i) in draft.categories"
          :key="i"
          v-model="draft.categories[i]!"
          :catalog="options.courses"
          @remove="draft.categories.splice(i, 1)"
        />
        <el-button @click="draft.categories.push(emptyCategory())">添加顶层类别</el-button>
        <p v-if="error" role="alert">{{ error }}</p>
        <el-button type="primary" native-type="submit" :disabled="busy || !draft.categories.length"
          >发布新版本</el-button
        >
      </form>
    </el-dialog>
    <el-dialog
      v-model="jsonOpen"
      title="结构化导入 / 导出"
      width="min(880px, 96vw)"
      :close-on-click-modal="false"
    >
      <p>
        这里是完整的方案 JSON（含组合模式、要求级别、课程池、匹配规则）。可修改后按此 JSON
        发布；也可以把当前版本的 JSON 另存为文件。
      </p>
      <el-input v-model="jsonText" type="textarea" :rows="20" spellcheck="false" />
      <p v-if="error" role="alert">{{ error }}</p>
      <el-button type="primary" :disabled="busy || !jsonText.trim()" @click="publishJson"
        >按此 JSON 发布</el-button
      >
    </el-dialog>
  </section>
</template>
<style scoped>
.line,
.fields {
  display: flex;
  align-items: end;
  flex-wrap: wrap;
  gap: 12px;
}
.field {
  display: grid;
  gap: 4px;
}
details {
  padding: 10px;
  background: var(--cms-bg-surface);
  border-bottom: 1px solid var(--cms-border-color);
}
summary {
  cursor: pointer;
}
</style>
