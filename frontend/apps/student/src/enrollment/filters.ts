import type { LocationQuery } from 'vue-router';
import type { Search } from './types';

export const blankFilters = (): Search => ({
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
  const values = blankFilters();
  for (const key of Object.keys(values) as (keyof Search)[]) {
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
  const values = clear ? blankFilters() : { ...filters };
  const query: LocationQuery = { ...currentQuery };
  for (const key of Object.keys(values) as (keyof Search)[]) {
    const value = values[key];
    if (value) query[key] = String(value);
    else delete query[key];
  }
  delete query.page;
  return query;
}
