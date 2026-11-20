<script setup lang="ts">
import SectionSchedule from './SectionSchedule.vue';
import { SECTION_STATUS_LABEL, formatCredits, formatDateTime } from '../schedule';
import type { Entry } from '../types';

defineProps<{ entry: Entry | null; termName: string }>();
const visible = defineModel<boolean>({ required: true });
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="
      entry ? `《${entry.section.name}》${entry.section.classCode} 班 · 课程详情` : '课程详情'
    "
    size="min(520px, 100vw)"
    append-to-body
  >
    <article v-if="entry" class="sd">
      <section class="sd-head" aria-label="详情摘要">
        <div class="sd-kv">
          <span class="sd-k">考核方式</span>
          <span v-if="entry.section.assessment" class="sd-v">{{ entry.section.assessment }}</span>
          <span v-else class="sd-v sd-pending">待发布</span>
        </div>
        <div class="sd-kv">
          <span class="sd-k">适用学期</span>
          <span class="sd-v">{{ termName }}</span>
        </div>
        <div class="sd-kv">
          <span class="sd-k">内容更新</span>
          <span v-if="entry.section.contentUpdatedAt" class="sd-v">{{
            formatDateTime(entry.section.contentUpdatedAt)
          }}</span>
          <span v-else class="sd-v sd-pending">待发布</span>
        </div>
      </section>

      <dl class="sd-facts">
        <div>
          <dt>课程号</dt>
          <dd class="cms-mono">{{ entry.section.code }}</dd>
        </div>
        <div>
          <dt>学分 / 类别</dt>
          <dd>{{ formatCredits(entry.section.credits) }} 学分 · {{ entry.section.category }}</dd>
        </div>
        <div>
          <dt>开课单位</dt>
          <dd>{{ entry.section.department }}</dd>
        </div>
        <div>
          <dt>教师 / 校区</dt>
          <dd>{{ entry.section.teacher }} · {{ entry.section.campus }}</dd>
        </div>
        <div>
          <dt>面向对象</dt>
          <dd>
            {{
              [
                entry.section.requiredMajor ? `${entry.section.requiredMajor}专业` : '',
                entry.section.requiredYear ? `${entry.section.requiredYear} 级` : '',
              ]
                .filter(Boolean)
                .join(' · ') || '不限'
            }}
          </dd>
        </div>
        <div>
          <dt>班级状态</dt>
          <dd>{{ SECTION_STATUS_LABEL[entry.section.status] }}</dd>
        </div>
        <div class="sd-wide">
          <dt>上课安排</dt>
          <dd><SectionSchedule :entry="entry" /></dd>
        </div>
      </dl>

      <section class="sd-block">
        <h3>课程简介</h3>
        <p v-if="entry.section.description">{{ entry.section.description }}</p>
        <p v-else class="sd-pending">待发布</p>
      </section>
      <section class="sd-block">
        <h3>教学大纲</h3>
        <p v-if="entry.section.syllabus" class="sd-pre">{{ entry.section.syllabus }}</p>
        <p v-else class="sd-pending">待发布</p>
      </section>
      <section class="sd-block">
        <h3>教学周历</h3>
        <p v-if="entry.section.calendar" class="sd-pre">{{ entry.section.calendar }}</p>
        <p v-else class="sd-pending">待发布</p>
      </section>
    </article>
  </el-drawer>
</template>

<style scoped>
.sd {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.sd-head {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 1px;
  background: var(--cms-border-color);
  border: 1px solid var(--cms-border-color);
  border-radius: 4px;
  overflow: hidden;
}

.sd-kv {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 10px;
  background: var(--cms-bg-subtle);
}

.sd-k {
  font-size: 12px;
  color: var(--cms-text-muted);
}

.sd-v {
  font-size: 13px;
  font-weight: 600;
}

.sd-pending {
  color: #b45309;
  font-weight: 600;
}

.sd-facts {
  margin: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
}

.sd-facts dt {
  font-size: 12px;
  color: var(--cms-text-muted);
}

.sd-facts dd {
  margin: 2px 0 0;
  font-size: 13px;
}

.sd-wide {
  grid-column: 1 / -1;
}

.sd-block h3 {
  margin: 0 0 4px;
  font-size: 14px;
  font-weight: 600;
  padding-left: 8px;
  border-left: 3px solid var(--cms-primary);
}

.sd-block p {
  margin: 0;
  font-size: 13px;
  color: var(--cms-text-secondary);
  line-height: 1.7;
}

.sd-pre {
  white-space: pre-line;
}

@media (max-width: 520px) {
  .sd-head,
  .sd-facts {
    grid-template-columns: 1fr;
  }
}
</style>
