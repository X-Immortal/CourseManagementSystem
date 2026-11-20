<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessageBox } from 'element-plus';
import { toApiClientError, type PortalAuthModule, type ProgramOption } from '@cms/shared';
interface Course {
  id: number;
  code: string;
  name: string;
  credits: number;
}
interface Rule {
  id: number;
  courseId: number;
  courseCode: string;
  courseName: string;
  catalogCredits: number;
  isRequired: boolean;
  recognizedCredits: number | null;
  recognitionRule: string;
}
interface Category {
  id: number;
  name: string;
  fullPath: string;
  parentId: number | null;
  minCredits: number;
  minCourses: number;
  sortOrder: number;
  notes: string;
  poolCredits: number;
  poolCourses: number;
  courses: Rule[];
  children: Category[];
}
interface Board {
  programs: ProgramOption[];
  selectedProgram: ProgramOption;
  categories: Category[];
  allCourses: Course[];
}
const props = defineProps<{ authModule: PortalAuthModule }>();
const api = props.authModule.apiClient;
const board = ref<Board | null>(null),
  chosen = ref<number>(),
  busy = ref(false),
  error = ref(''),
  formError = ref(''),
  success = ref(''),
  show = ref(false);
const mode = ref<'version' | 'category' | 'rule'>('version'),
  editing = ref<number>(),
  parent = ref<number>();
const version = ref({
  code: '',
  name: '',
  major: '',
  entryYear: 2024,
  studyType: '主修',
  totalCredits: 0,
  description: '',
});
const cat = ref({ name: '', minCredits: 0, minCourses: 0, sortOrder: 1, notes: '' });
const rule = ref({
  courseId: undefined as number | undefined,
  isRequired: false,
  recognizedCredits: undefined as number | undefined,
  recognitionRule: '',
});
const categories = computed(() => {
  const result: Category[] = [];
  function flatten(nodes: Category[]) {
    for (const n of nodes) {
      result.push(n);
      flatten(n.children);
    }
  }
  flatten(board.value?.categories ?? []);
  return result;
});
const active = computed(
  () => categories.value.find((c) => c.id === chosen.value) ?? categories.value[0],
);
const title = computed(
  () =>
    (editing.value ? '编辑' : '新增') +
    { version: '培养方案版本', category: '要求类别', rule: '课程归属' }[mode.value],
);
let seq = 0;
async function load(programId?: number) {
  const id = ++seq;
  busy.value = true;
  error.value = '';
  try {
    const res = await api.get<Board>('/admin/progress/programs', { params: { programId } });
    if (id === seq) {
      board.value = res.data;
      chosen.value = undefined;
    }
  } catch (e) {
    if (id === seq) error.value = toApiClientError(e).message;
  } finally {
    if (id === seq) busy.value = false;
  }
}
function open(which: typeof mode.value, id?: number, parentId?: number) {
  mode.value = which;
  editing.value = id;
  parent.value = parentId;
  formError.value = '';
  success.value = '';
  if (which === 'version') {
    const p = id ? board.value?.selectedProgram : null;
    version.value = {
      code: p?.code ?? '',
      name: p?.name ?? '',
      major: p?.major ?? '',
      entryYear: p?.entryYear ?? 2025,
      studyType: p?.studyType ?? '主修',
      totalCredits: p?.totalCredits ?? 150,
      description: p?.description ?? '',
    };
  }
  if (which === 'category') {
    const c = id ? active.value : null;
    cat.value = {
      name: c?.name ?? '',
      minCredits: c?.minCredits ?? 0,
      minCourses: c?.minCourses ?? 0,
      sortOrder: c?.sortOrder ?? 1,
      notes: c?.notes ?? '',
    };
  }
  if (which === 'rule') {
    const r = active.value?.courses.find((v) => v.courseId === id);
    rule.value = {
      courseId: r?.courseId,
      isRequired: r?.isRequired ?? false,
      recognizedCredits: r?.recognizedCredits ?? undefined,
      recognitionRule: r?.recognitionRule ?? '',
    };
  }
  show.value = true;
}
async function save() {
  if (!board.value || busy.value) return;
  const base = '/admin/progress';
  const id = editing.value;
  formError.value = '';
  if (mode.value === 'rule' && !rule.value.courseId) {
    formError.value = '请选择课程。';
    return;
  }
  if (mode.value === 'category' && !cat.value.name.trim()) {
    formError.value = '请填写类别名称。';
    return;
  }
  if (
    mode.value === 'version' &&
    (!version.value.code.trim() || !version.value.name.trim() || !version.value.major.trim())
  ) {
    formError.value = '请填写方案编号、名称与专业。';
    return;
  }
  busy.value = true;
  try {
    let res;
    if (mode.value === 'version')
      res = id
        ? await api.put<Board>(base + '/programs/' + id, version.value)
        : await api.post<Board>(base + '/programs', version.value);
    else if (mode.value === 'category')
      res = id
        ? await api.put<Board>(base + '/categories/' + id, cat.value)
        : await api.post<Board>(
            base + '/programs/' + board.value.selectedProgram.id + '/categories',
            { ...cat.value, parentId: parent.value ?? null },
          );
    else
      res = await api.put<Board>(base + '/categories/' + active.value?.id + '/courses', {
        ...rule.value,
        recognizedCredits: rule.value.recognizedCredits ?? null,
      });
    board.value = res.data;
    show.value = false;
    success.value = title.value + '已保存。';
  } catch (e) {
    formError.value = toApiClientError(e).message;
  } finally {
    busy.value = false;
  }
}
async function remove(r: Rule) {
  if (!active.value || busy.value) return;
  try {
    await ElMessageBox.confirm('解除《' + r.courseName + '》与本类别的归属关系？', '解除课程归属', {
      confirmButtonText: '解除归属',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  busy.value = true;
  try {
    board.value = (
      await api.delete<Board>(
        '/admin/progress/categories/' + active.value.id + '/courses/' + r.courseId,
      )
    ).data;
    success.value = '已解除课程归属。';
  } catch (e) {
    error.value = toApiClientError(e).message;
  } finally {
    busy.value = false;
  }
}
onMounted(() => load());
</script>
<template>
  <div class="program">
    <el-alert v-if="error" type="error" :title="error"
      ><el-button text @click="load()">重试</el-button></el-alert
    ><el-alert v-if="success" type="success" :title="success" @close="success = ''" />
    <div class="bar">
      <el-select
        aria-label="培养方案版本"
        :model-value="board?.selectedProgram.id"
        :disabled="busy"
        @change="load"
        ><el-option
          v-for="v in board?.programs"
          :key="v.id"
          :value="v.id"
          :label="v.name" /></el-select
      ><el-button @click="open('version')">新增版本</el-button
      ><el-button v-if="board" @click="open('version', board.selectedProgram.id)"
        >编辑版本</el-button
      >
    </div>
    <template v-if="board"
      ><p class="intro">
        {{ board.selectedProgram.code }} · {{ board.selectedProgram.totalCredits }} 学分 ·
        {{ board.selectedProgram.description }}
      </p>
      <div class="cols">
        <section>
          <div class="row">
            <h3>要求类别</h3>
            <el-button link type="primary" @click="open('category')">新增顶级类别</el-button>
          </div>
          <button
            v-for="c in categories"
            :key="c.id"
            class="node"
            :class="{ active: c.id === active?.id }"
            :style="{ paddingLeft: c.parentId ? '26px' : '8px' }"
            @click="chosen = c.id"
          >
            {{ c.name }}
          </button>
        </section>
        <section v-if="active">
          <div class="row">
            <h3>{{ active.fullPath }}</h3>
            <div>
              <el-button link type="primary" @click="open('category', active.id)"
                >编辑要求</el-button
              ><el-button link type="primary" @click="open('category', undefined, active.id)"
                >新增子类</el-button
              >
            </div>
          </div>
          <p>
            最低 {{ active.minCredits }} 学分 / {{ active.minCourses }} 门 · 课程池
            {{ active.poolCredits }} 学分 / {{ active.poolCourses }} 门
          </p>
          <p>{{ active.notes || '暂无备注' }}</p>
          <div class="row">
            <h3>直属课程</h3>
            <el-button size="small" type="primary" @click="open('rule')">添加课程归属</el-button>
          </div>
          <article v-for="r in active.courses" :key="r.id">
            <b>{{ r.courseName }}</b> · {{ r.courseCode }} · {{ r.isRequired ? '必选' : '可选' }}
            <p>
              目录 {{ r.catalogCredits }} 学分 · 认定
              {{ r.recognizedCredits ?? r.catalogCredits }} 学分 ·
              {{ r.recognitionRule || '按目录学分认定' }}
            </p>
            <el-button link type="primary" @click="open('rule', r.courseId)">编辑归属</el-button
            ><el-button link type="danger" @click="remove(r)">解除归属</el-button>
          </article>
          <p v-if="!active.courses.length">此类别没有直属课程。</p>
        </section>
      </div></template
    >
    <el-dialog v-model="show" :title="title" width="min(560px,96vw)" :close-on-click-modal="false"
      ><el-form label-position="top">
        <template v-if="mode === 'version'"
          ><el-form-item label="方案编号"><el-input v-model="version.code" /></el-form-item
          ><el-form-item label="方案名称"><el-input v-model="version.name" /></el-form-item>
          <div class="pair">
            <el-form-item label="专业"
              ><el-input v-model="version.major" :disabled="!!editing" /></el-form-item
            ><el-form-item label="入学年级"
              ><el-input-number
                v-model="version.entryYear"
                :disabled="!!editing"
                :min="2000"
                :max="2200"
            /></el-form-item>
          </div>
          <div class="pair">
            <el-form-item label="修读类型"
              ><el-input v-model="version.studyType" :disabled="!!editing" /></el-form-item
            ><el-form-item label="最低总学分"
              ><el-input-number v-model="version.totalCredits" :min="0" :precision="2"
            /></el-form-item>
          </div>
          <el-form-item label="说明"
            ><el-input v-model="version.description" type="textarea" /></el-form-item
        ></template>
        <template v-if="mode === 'category'"
          ><el-form-item label="类别名称"><el-input v-model="cat.name" /></el-form-item>
          <div class="pair">
            <el-form-item label="最低学分"
              ><el-input-number v-model="cat.minCredits" :min="0" :precision="2" /></el-form-item
            ><el-form-item label="最低门数"
              ><el-input-number v-model="cat.minCourses" :min="0" :precision="0"
            /></el-form-item>
          </div>
          <el-form-item label="类别备注"
            ><el-input v-model="cat.notes" type="textarea" /></el-form-item
        ></template>
        <template v-if="mode === 'rule'"
          ><el-form-item label="课程"
            ><el-select
              v-model="rule.courseId"
              :disabled="!!editing"
              filterable
              placeholder="查找课程"
              ><el-option
                v-for="c in board?.allCourses"
                :key="c.id"
                :value="c.id"
                :label="c.code + ' · ' + c.name" /></el-select></el-form-item
          ><el-form-item
            ><el-checkbox v-model="rule.isRequired">本类别必选课程</el-checkbox></el-form-item
          ><el-form-item label="指定认定学分"
            ><el-input-number
              v-model="rule.recognizedCredits"
              :min="0"
              :max="30"
              :precision="2"
              :controls="false"
              placeholder="留空按目录学分" /></el-form-item
          ><el-form-item label="认定依据"
            ><el-input v-model="rule.recognitionRule" type="textarea" /></el-form-item
        ></template>
        <el-alert v-if="formError" :title="formError" type="error" :closable="false" /></el-form
      ><template #footer
        ><el-button @click="show = false">取消</el-button
        ><el-button type="primary" :loading="busy" @click="save">保存</el-button></template
      ></el-dialog
    >
  </div>
</template>
<style scoped>
.program {
  background: #fff;
  padding: 18px;
  border: 1px solid #d7e0ea;
  border-radius: 7px;
}
.bar,
.row {
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
}
.bar .el-select {
  width: min(320px, 100%);
}
.intro {
  color: #536579;
}
.cols {
  display: grid;
  grid-template-columns: minmax(170px, 1fr) minmax(0, 2.6fr);
  gap: 18px;
}
.row {
  justify-content: space-between;
}
h3 {
  margin: 8px 0;
}
.node {
  display: block;
  width: 100%;
  border: 0;
  border-bottom: 1px solid #e3e9ef;
  padding: 10px;
  text-align: left;
  background: white;
  color: #20415c;
  cursor: pointer;
}
.node.active {
  background: #e8f1f7;
  font-weight: 650;
}
.pair {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.pair .el-input-number {
  max-width: 100%;
}
article {
  padding: 12px 0;
  border-top: 1px solid #dae2ec;
}
p {
  margin: 8px 0 12px;
}
@media (max-width: 700px) {
  .cols {
    grid-template-columns: 1fr;
  }
}
</style>
