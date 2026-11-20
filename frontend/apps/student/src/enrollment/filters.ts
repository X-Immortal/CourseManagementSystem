import type { LocationQuery, LocationQueryRaw } from 'vue-router';
import { formatPeriods, isEnrolled, isFull, weekdayLabel } from './schedule';
import type { Entry } from './types';

export interface FilterState {
  keyword: string;
  campus: string;
  department: string;
  category: string;
  courseCodes: string[];
  weekday: number | null;
  period: number | null;
  hideFull: boolean;
  hideConflict: boolean;
}

export type FilterKey = keyof FilterState;

/** 列表状态全部写入路由 query，返回、刷新或从其他页面回到工作区时保持一致。 */
export const LIST_QUERY_KEYS = [
  'q',
  'campus',
  'department',
  'category',
  'courseCodes',
  'weekday',
  'period',
  'hideFull',
  'hideConflict',
  'page',
  'preview',
] as const;

function text(value: unknown): string {
  const raw = Array.isArray(value) ? value[0] : value;
  return typeof raw === 'string' ? raw.trim() : '';
}

function integer(value: unknown, min: number, max: number): number | null {
  const parsed = Number.parseInt(text(value), 10);
  return Number.isInteger(parsed) && parsed >= min && parsed <= max ? parsed : null;
}

export function readFilters(query: LocationQuery): FilterState {
  return {
    keyword: text(query.q),
    campus: text(query.campus),
    department: text(query.department),
    category: text(query.category),
    courseCodes: text(query.courseCodes)
      .split(/[,，\s]+/)
      .map((code) => code.trim())
      .filter(Boolean),
    weekday: integer(query.weekday, 1, 7),
    period: integer(query.period, 1, 12),
    hideFull: text(query.hideFull) === '1',
    hideConflict: text(query.hideConflict) === '1',
  };
}

export function readPage(query: LocationQuery): number {
  return integer(query.page, 1, 999) ?? 1;
}

export function readPreview(query: LocationQuery): number | null {
  return integer(query.preview, 1, Number.MAX_SAFE_INTEGER);
}

export function filtersToQuery(state: FilterState): LocationQueryRaw {
  return {
    q: state.keyword || undefined,
    campus: state.campus || undefined,
    department: state.department || undefined,
    category: state.category || undefined,
    courseCodes: state.courseCodes.length ? state.courseCodes.join(',') : undefined,
    weekday: state.weekday ? String(state.weekday) : undefined,
    period: state.period ? String(state.period) : undefined,
    hideFull: state.hideFull ? '1' : undefined,
    hideConflict: state.hideConflict ? '1' : undefined,
  };
}

export function emptyFilters(): FilterState {
  return {
    keyword: '',
    campus: '',
    department: '',
    category: '',
    courseCodes: [],
    weekday: null,
    period: null,
    hideFull: false,
    hideConflict: false,
  };
}

export function clearFilter(state: FilterState, key: FilterKey): FilterState {
  return { ...state, [key]: emptyFilters()[key] };
}

export function hasAnyFilter(state: FilterState): boolean {
  return describeConditions(state).length > 0;
}

export interface ConditionChip {
  key: FilterKey;
  label: string;
}

export function describeConditions(state: FilterState): ConditionChip[] {
  const chips: ConditionChip[] = [];
  if (state.keyword) chips.push({ key: 'keyword', label: `关键词“${state.keyword}”` });
  if (state.courseCodes.length)
    chips.push({ key: 'courseCodes', label: `培养缺口课程号 ${state.courseCodes.join('、')}` });
  if (state.category) chips.push({ key: 'category', label: `类别：${state.category}` });
  if (state.campus) chips.push({ key: 'campus', label: `校区：${state.campus}` });
  if (state.department) chips.push({ key: 'department', label: `开课单位：${state.department}` });
  if (state.weekday) chips.push({ key: 'weekday', label: `上课：${weekdayLabel(state.weekday)}` });
  if (state.period)
    chips.push({ key: 'period', label: `节次：${formatPeriods(state.period, state.period)}` });
  if (state.hideFull) chips.push({ key: 'hideFull', label: '隐藏已满' });
  if (state.hideConflict) chips.push({ key: 'hideConflict', label: '隐藏确定冲突' });
  return chips;
}

export function matchesEntry(entry: Entry, state: FilterState): boolean {
  const { section } = entry;
  if (state.keyword) {
    const needle = state.keyword.toLowerCase();
    const haystack = `${section.code} ${section.name} ${section.teacher}`.toLowerCase();
    if (!haystack.includes(needle)) return false;
  }
  if (state.courseCodes.length && !state.courseCodes.includes(section.code)) return false;
  if (state.category && section.category !== state.category) return false;
  if (state.campus && section.campus !== state.campus) return false;
  if (state.department && section.department !== state.department) return false;
  if (state.weekday || state.period) {
    const hit = entry.slots.some(
      (slot) =>
        (!state.weekday || slot.weekday === state.weekday) &&
        (!state.period || (slot.firstPeriod <= state.period && state.period <= slot.lastPeriod)),
    );
    if (!hit) return false;
  }
  // 本人已选班级始终可见；自由/待定班级没有确定冲突，不会被“隐藏确定冲突”隐藏。
  if (state.hideFull && isFull(entry) && !isEnrolled(entry)) return false;
  if (state.hideConflict && entry.check.conflicts.length > 0 && !isEnrolled(entry)) return false;
  return true;
}

export interface CourseGroup {
  courseId: number;
  code: string;
  name: string;
  entries: Entry[];
}

export function groupByCourse(entries: readonly Entry[]): CourseGroup[] {
  const groups = new Map<number, CourseGroup>();
  for (const entry of entries) {
    const { section } = entry;
    const group = groups.get(section.courseId);
    if (group) group.entries.push(entry);
    else
      groups.set(section.courseId, {
        courseId: section.courseId,
        code: section.code,
        name: section.name,
        entries: [entry],
      });
  }
  return [...groups.values()];
}

export function distinctValues(
  entries: readonly Entry[],
  pick: (entry: Entry) => string,
): string[] {
  return [...new Set(entries.map(pick).filter(Boolean))].sort((a, b) =>
    a.localeCompare(b, 'zh-CN'),
  );
}
