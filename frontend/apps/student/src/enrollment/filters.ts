import type { LocationQuery } from 'vue-router';
import {
  PRIMARY_TABS,
  SORT_OPTIONS,
  SUB_TABS,
  type Search,
  type SectionSubTab,
  type SectionTab,
  type SortMode,
} from './types';

export const DEFAULT_TAB: SectionTab = 'MAJOR';
export const DEFAULT_SORT: SortMode = 'RECOMMENDED';

const PRIMARY_TAB_SET = new Set<string>(PRIMARY_TABS.map((t) => t.key));
const SORT_SET = new Set<string>(SORT_OPTIONS.map((o) => o.value));

export function defaultSubTabFor(tab: SectionTab): SectionSubTab {
  const subs = SUB_TABS[tab];
  return subs?.length ? subs[0]!.key : '';
}

export function normalizeTab(value: unknown): SectionTab {
  if (typeof value === 'string' && PRIMARY_TAB_SET.has(value)) {
    return value as SectionTab;
  }
  return DEFAULT_TAB;
}

export function normalizeSubTab(tab: SectionTab, value: unknown): SectionSubTab {
  const subs = SUB_TABS[tab];
  if (!subs?.length) return '';
  if (typeof value === 'string' && subs.some((s) => s.key === value)) {
    return value as SectionSubTab;
  }
  return subs[0]!.key;
}

export function normalizeSort(value: unknown): SortMode {
  if (typeof value === 'string' && SORT_SET.has(value)) {
    return value as SortMode;
  }
  return DEFAULT_SORT;
}

export const blankFilters = (tab: SectionTab = DEFAULT_TAB, subTab?: SectionSubTab): Search => ({
  tab,
  subTab: normalizeSubTab(tab, subTab),
  sort: DEFAULT_SORT,
  keyword: '',
  code: '',
  name: '',
  teacher: '',
  campus: '',
  department: '',
  category: '',
  categoryId: '',
  courseId: '',
  week: '',
  weekday: '',
  period: '',
  firstPeriod: '',
  lastPeriod: '',
  hideFull: false,
  hideConflict: false,
});

export function filtersFromQuery(query: LocationQuery): Search {
  const tab = normalizeTab(query.tab);
  const subTab = normalizeSubTab(tab, query.subTab);
  const sort = normalizeSort(query.sort);
  const values = blankFilters(tab, subTab);
  values.sort = sort;
  for (const key of Object.keys(values) as (keyof Search)[]) {
    if (key === 'tab' || key === 'subTab' || key === 'sort') continue;
    const item = query[key];
    if (key === 'hideFull' || key === 'hideConflict') values[key] = item === 'true';
    else values[key] = typeof item === 'string' ? item : '';
  }
  return values;
}

export function queryFromFilters(
  currentQuery: LocationQuery,
  filters: Search,
  clear = false,
): LocationQuery {
  const values = clear
    ? blankFilters(filters.tab, filters.subTab)
    : {
        ...filters,
        subTab: normalizeSubTab(filters.tab, filters.subTab),
      };
  const query: LocationQuery = { ...currentQuery };
  for (const key of Object.keys(values) as (keyof Search)[]) {
    if (key === 'tab') {
      if (values.tab !== DEFAULT_TAB) query.tab = values.tab;
      else delete query.tab;
      continue;
    }
    if (key === 'subTab') {
      const def = defaultSubTabFor(values.tab);
      if (values.subTab && (values.tab !== DEFAULT_TAB || values.subTab !== def)) {
        query.subTab = values.subTab;
      } else {
        delete query.subTab;
      }
      continue;
    }
    if (key === 'sort') {
      if (values.sort !== DEFAULT_SORT) query.sort = values.sort;
      else delete query.sort;
      continue;
    }
    const value = values[key];
    if (value) query[key] = String(value);
    else delete query[key];
  }
  delete query.page;
  return query;
}
