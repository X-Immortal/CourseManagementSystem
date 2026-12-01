import { describe, expect, it } from 'vitest';
import { blankFilters, filtersFromQuery, queryFromFilters } from './filters';

describe('enrollment filters', () => {
  it('parses URL query into search filters and handles boolean flags', () => {
    const parsed = filtersFromQuery({
      keyword: '人机交互',
      weekday: '2',
      period: '3',
      hideFull: 'true',
      hideConflict: 'false',
      campus: ['主校区', '东校区'],
    });

    expect(parsed).toEqual({
      ...blankFilters(),
      keyword: '人机交互',
      weekday: '2',
      period: '3',
      hideFull: true,
      hideConflict: false,
      campus: '',
    });
  });

  it('serializes active filters into query while stripping empty values and page', () => {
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
  });

  it('clears all filter fields and page when clear=true while keeping termId', () => {
    const filters = {
      ...blankFilters(),
      keyword: '数据结构',
      hideFull: true,
      categoryId: '5',
    };
    const cleared = queryFromFilters(
      { termId: '2', page: '2', keyword: '数据结构', hideFull: 'true', categoryId: '5' },
      filters,
      true,
    );

    expect(cleared).toEqual({ termId: '2' });
  });
});
