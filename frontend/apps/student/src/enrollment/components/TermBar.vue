<script setup lang="ts">
import { computed } from 'vue';
import { formatClock, formatDateTime } from '../schedule';
import type { Term } from '../types';

const props = defineProps<{
  title: string;
  terms: Term[];
  termId: number | null;
  termName: string;
  termsError: string | null;
  window: { opens: string; closes: string; state: 'upcoming' | 'open' | 'closed' } | null;
  checkedAt: string | null;
  loading: boolean;
}>();

const emit = defineEmits<{ select: [termId: number]; refresh: [] }>();

const options = computed(() => {
  if (props.termId !== null && !props.terms.some((term) => term.id === props.termId)) {
    return [{ id: props.termId, name: props.termName }, ...props.terms];
  }
  return props.terms;
});

const windowText = computed(() => {
  const window = props.window;
  if (!window) return '';
  if (window.state === 'open') return `补选开放中 · ${formatDateTime(window.closes)} 截止`;
  if (window.state === 'upcoming') return `补选将于 ${formatDateTime(window.opens)} 开放`;
  return `补选已于 ${formatDateTime(window.closes)} 结束`;
});

function handleChange(value: number | string): void {
  emit('select', Number(value));
}
</script>

<template>
  <header class="tb">
    <div class="tb-main">
      <h1 class="tb-title">{{ title }}</h1>
      <label class="tb-term">
        <span class="tb-label">学期</span>
        <el-select
          :model-value="termId ?? undefined"
          placeholder="选择学期"
          class="tb-select"
          aria-label="切换学期"
          @change="handleChange"
        >
          <el-option v-for="term in options" :key="term.id" :label="term.name" :value="term.id" />
        </el-select>
      </label>
      <span v-if="window" class="tb-window" :class="`tb-window--${window.state}`" role="status">{{
        windowText
      }}</span>
    </div>
    <div class="tb-side">
      <slot />
      <span class="tb-checked cms-tabular" aria-live="polite">
        {{ loading ? '正在同步正式数据…' : `数据核对于 ${formatClock(checkedAt)}` }}
      </span>
      <el-button size="small" :loading="loading" @click="emit('refresh')">刷新</el-button>
    </div>
    <p v-if="termsError" class="tb-error" role="alert">
      学期列表加载失败（{{ termsError }}），当前按地址中的学期编号显示。
    </p>
  </header>
</template>

<style scoped>
.tb {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px 16px;
  padding: 12px 16px;
  background: var(--cms-bg-surface);
  border: 1px solid var(--cms-border-color);
  border-radius: 6px;
}

.tb-main,
.tb-side {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 14px;
}

.tb-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.tb-term {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.tb-label {
  font-size: 13px;
  color: var(--cms-text-secondary);
}

.tb-select {
  width: 200px;
}

.tb-window {
  padding: 2px 8px;
  font-size: 12px;
  border-radius: 3px;
  border: 1px solid;
}

.tb-window--open {
  color: #166534;
  background: #f0fdf4;
  border-color: #bbf7d0;
}

.tb-window--upcoming {
  color: #1e40af;
  background: var(--cms-primary-soft);
  border-color: #bfdbfe;
}

.tb-window--closed {
  color: var(--cms-text-secondary);
  background: var(--cms-bg-subtle);
  border-color: var(--cms-border-color);
}

.tb-checked {
  font-size: 12px;
  color: var(--cms-text-muted);
}

.tb-error {
  flex-basis: 100%;
  margin: 0;
  font-size: 12px;
  color: #b45309;
}
</style>
