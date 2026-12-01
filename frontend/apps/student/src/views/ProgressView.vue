<script setup lang="ts">
import { ElAlert, ElButton, ElOption, ElSelect, ElTabPane, ElTabs, ElTag } from 'element-plus';
import { useStudentProgress } from '../progress/useStudentProgress';
import { gradeText, recognitionLabels, ResultHistory } from '@cms/shared/progress';
const {
  data,
  error,
  loading,
  reload,
  termId,
  selectedCategory,
  historyId,
  recordFilter,
  tab,
  records,
  drill,
} = useStudentProgress();
function search(categoryId: number, courseId?: number) {
  return { path: '/workspace', query: { termId: String(termId.value), categoryId, courseId } };
}
</script>
<template>
  <section class="progress-page">
    <h1>培养进度</h1>
    <p v-if="loading">正在读取培养进度…</p>
    <el-alert v-if="error" type="error" :closable="false"
      ><span>{{ error }}</span> <el-button @click="reload">重新读取</el-button></el-alert
    >
    <template v-if="data">
      <header class="plan-title">
        <div>
          <h2>{{ data.version?.name || '培养方案未配置' }}</h2>
          <span v-if="data.version"
            >{{ data.version.code }} · {{ data.version.entryYear }} 级 · {{ data.version.major }} ·
            {{ data.version.studyType }}</span
          >
          <span v-else>教务绑定方案后即可查看类别要求。</span>
        </div>
        <span v-if="data.version"
          >最低要求 <strong>{{ data.version.minCredits }}</strong> 学分</span
        >
      </header>
      <div class="totals">
        <div>
          <span>已完成</span><strong>{{ data.counts.completedCredits }} <small>学分</small></strong
          >{{ data.counts.completedCourses }} 门
        </div>
        <div>
          <span>本学期在修</span
          ><strong>{{ data.counts.studyingCredits }} <small>目录学分</small></strong
          >{{ data.counts.studyingCourses }} 门 · {{ data.pendingConfirmation }} 门待确认
        </div>
        <div>
          <span>尚缺</span
          ><strong
            >{{ data.version ? data.counts.remainingCredits : '—' }} <small>学分</small></strong
          >{{ data.version ? data.counts.remainingCourses : '—' }} 门
        </div>
        <div>
          <span>待认定</span><strong>{{ data.pendingRecognition }} <small>门</small></strong
          ><el-button
            link
            type="primary"
            @click="
              tab = 'results';
              recordFilter = 'pending';
              selectedCategory = null;
            "
          >
            查看修读记录
          </el-button>
        </div>
      </div>
      <el-tabs v-model="tab">
        <el-tab-pane name="plan" label="类别要求">
          <p>{{ data.version?.notes }}</p>
          <details
            v-for="c in data.categories"
            :key="c.id"
            class="category"
            :style="{ marginLeft: Math.min(c.depth, 3) * 12 + 'px' }"
          >
            <summary>
              <strong>{{ c.name }}</strong> {{ c.counts.completedCredits }} /
              {{ c.minCredits }} 学分 {{ c.counts.completedCourses }} / {{ c.minCourses }} 门
            </summary>
            <p>{{ c.path }} {{ c.notes }}</p>
            <p>
              课程池共 {{ c.poolCourses }} 门、{{ c.poolCredits }} 认定学分。在修
              {{ c.counts.studyingCourses }} 门、{{ c.counts.studyingCredits }} 学分。尚缺
              {{ c.counts.remainingCourses }} 门、{{ c.counts.remainingCredits }} 学分。
            </p>
            <p v-if="c.missingRequired.length">
              尚缺必选课
              <router-link
                v-for="item in c.missingRequired"
                :key="item.courseId"
                :to="search(c.id, item.courseId)"
                >{{ item.code }} {{ item.name }}
              </router-link>
            </p>
            <ul v-if="c.courses.length">
              <li v-for="item in c.courses" :key="item.courseId">
                {{ item.code }} · {{ item.name }} · {{ item.required ? '必选' : '可选' }} · 目录
                {{ item.catalogCredits }} / 认定 {{ item.credits }} 学分 · {{ item.ruleNote }}
              </li>
            </ul>
            <router-link
              v-if="c.counts.remainingCourses || c.counts.remainingCredits"
              :to="search(c.id)"
              >查找本类别教学班</router-link
            >
            <el-button link type="primary" @click="drill(c.id)">查看确认记录</el-button>
          </details>
        </el-tab-pane>
        <el-tab-pane name="current" label="本学期在修">
          <p v-if="!data.studying.length">本学期暂无在修课程。</p>
          <article v-for="s in data.studying" :key="s.sectionId">
            <strong>{{ s.name }}</strong>
            <p>
              {{ s.code }} · {{ s.classCode }} 班 · {{ s.credits }} 目录学分 ·
              {{ s.pendingConfirmation ? '成绩待确认' : '正式在修' }}
            </p>
          </article>
        </el-tab-pane>
        <el-tab-pane name="results" label="已确认修读记录">
          <div class="filters">
            <div class="filter-field">
              <span>类别</span>
              <el-select
                :model-value="selectedCategory ?? ''"
                aria-label="类别"
                style="width: 220px"
                @update:model-value="
                  (val) => (selectedCategory = typeof val === 'number' ? val : null)
                "
              >
                <el-option value="" label="全部类别" />
                <el-option v-for="c in data.categories" :key="c.id" :value="c.id" :label="c.path" />
              </el-select>
            </div>
            <div class="filter-field">
              <span>认定情况</span>
              <el-select v-model="recordFilter" aria-label="认定情况" style="width: 140px">
                <el-option value="all" label="全部记录" />
                <el-option value="pending" label="待认定" />
              </el-select>
            </div>
          </div>
          <p v-if="!records.length">截至所选学期，当前条件下暂无确认记录。</p>
          <article v-for="r in records" :key="r.id">
            <strong>{{ r.courseCode }} · {{ r.courseName }}</strong>
            <el-tag>{{ recognitionLabels[r.recognition] }}</el-tag>
            <p>
              {{ r.termName }} · {{ r.classCode ? r.classCode + ' 班' : '教务直录' }} ·
              {{ gradeText(r.score, r.gradeLabel, r.passed) }}
            </p>
            <p>
              目录 {{ r.catalogCredits }} / 认定 {{ r.recognizedCredits ?? '—' }} 学分 ·
              {{ r.versionCode || '未绑定方案' }} · {{ r.categoryPath || '归属待定' }}
            </p>
            <p>
              {{ r.ruleNote }} {{ r.pendingReason }} · {{ r.confirmedName }} 确认于
              {{ new Date(r.confirmedAt).toLocaleString() }}
            </p>
            <el-button link type="primary" @click="historyId = historyId === r.id ? null : r.id">
              {{ historyId === r.id ? '收起更正记录' : '查看更正记录' }}
            </el-button>
            <ResultHistory v-if="historyId === r.id" :id="r.id" role="student" />
          </article>
        </el-tab-pane>
      </el-tabs>
    </template>
  </section>
</template>
<style scoped>
.progress-page {
  max-width: 1120px;
  margin: auto;
}
.plan-title,
.totals,
.filters {
  display: flex;
  gap: 18px;
  flex-wrap: wrap;
}
.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;
}
.plan-title {
  align-items: center;
  justify-content: space-between;
}
.plan-title h2 {
  margin: 0;
}
.plan-title span,
.totals span {
  color: var(--cms-text-secondary);
}
.totals {
  gap: 0;
  margin: 22px 0;
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 6px;
}
.totals > div {
  flex: 1;
  min-width: 140px;
  padding: 16px;
  display: grid;
  justify-items: start;
}
.totals strong {
  font-size: 25px;
}
.totals small {
  font-size: 12px;
  font-weight: 400;
}
.category,
article {
  background: var(--cms-bg-surface);
  border-bottom: 1px solid var(--cms-border-color);
  padding: 14px 18px;
}
summary {
  cursor: pointer;
}
.category summary::marker {
  color: var(--cms-primary);
}
a {
  color: var(--cms-primary);
}
</style>
