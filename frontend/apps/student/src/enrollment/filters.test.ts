import { describe, expect, it } from 'vitest';
import {
  DEFAULT_SORT,
  DEFAULT_TAB,
  blankFilters,
  defaultSubTabFor,
  filtersFromQuery,
  queryFromFilters,
} from './filters';

describe('enrollment filters', () => {
  it('defaults to MAJOR tab and RECOMMENDED sort', () => {
    const parsed = filtersFromQuery({});
    expect(parsed.tab).toBe(DEFAULT_TAB);
    expect(parsed.subTab).toBe('');
    expect(parsed.sort).toBe(DEFAULT_SORT);
  });

  it('parses URL query into search filters and resolves valid subTab for PUBLIC / GENERAL_REQUIRED', () => {
    const parsed = filtersFromQuery({
      tab: 'PUBLIC',
      subTab: 'SCIENCE_LIGHT',
      sort: 'SEATS',
      keyword: '人机交互',
      weekday: '2',
      period: '3',
      hideFull: 'true',
      hideConflict: 'false',
      campus: ['主校区', '东校区'],
    });

    expect(parsed).toEqual({
      ...blankFilters('PUBLIC', 'SCIENCE_LIGHT'),
      sort: 'SEATS',
      keyword: '人机交互',
      weekday: '2',
      period: '3',
      hideFull: true,
      hideConflict: false,
      campus: '',
    });

    // Missing or invalid subTab falls back to default subTab for that primary tab
    expect(filtersFromQuery({ tab: 'GENERAL_REQUIRED', subTab: 'INVALID' }).subTab).toBe(
      defaultSubTabFor('GENERAL_REQUIRED'),
    );
  });

  it('serializes active filters into query while stripping empty values, defaults, and page', () => {
    const filters = {
      ...blankFilters(),
      keyword: '数据结构',
      hideFull: true,
      weekday: '1',
    };
    const next = queryFromFilters({ termId: '2', page: '3', campus: '旧校区' }, filters);

    expect(next).toEqual({
      termId: '2',
      keyword: '数据结构',
      hideFull: 'true',
      weekday: '1',
    });

    const pubFilters = {
      ...blankFilters('PUBLIC', 'SCIENCE_LIGHT'),
      sort: 'CREDITS' as const,
    };
    expect(queryFromFilters({ termId: '2' }, pubFilters)).toEqual({
      termId: '2',
      tab: 'PUBLIC',
      subTab: 'SCIENCE_LIGHT',
      sort: 'CREDITS',
    });
  });

  it('clears search filter fields and page when clear=true while keeping termId and current tab', () => {
    const filters = {
      ...blankFilters('GENERAL_REQUIRED', 'POLITICS_MILITARY'),
      keyword: '数据结构',
      hideFull: true,
      categoryId: '5',
    };
    const cleared = queryFromFilters(
      {
        termId: '2',
        page: '2',
        tab: 'GENERAL_REQUIRED',
        subTab: 'POLITICS_MILITARY',
        keyword: '数据结构',
        hideFull: 'true',
        categoryId: '5',
      },
      filters,
      true,
    );

    expect(cleared).toEqual({
      termId: '2',
      tab: 'GENERAL_REQUIRED',
      subTab: 'POLITICS_MILITARY',
    });
  });
});
