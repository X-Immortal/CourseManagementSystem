import type { AxiosInstance } from 'axios';
import type {
  Entry,
  EventRow,
  FilterOptions,
  Gap,
  Notice,
  RecommendationResponse,
  Search,
  SearchPage,
  Source,
} from './types';
export function enrollmentApi(http: AxiosInstance) {
  return {
    async search(
      termId: number,
      filters: Search,
      page: number,
      size: number,
      options?: { autoRoute?: boolean },
    ) {
      const params: Record<string, unknown> = Object.fromEntries(
        Object.entries(filters).filter(([, v]) => v !== '' && v !== false),
      );
      if (options?.autoRoute) {
        delete params.tab;
        delete params.subTab;
      }
      return (
        await http.get<SearchPage>('/student/sections', {
          params: { ...params, termId, page, size },
        })
      ).data;
    },
    async detail(id: number) {
      return (await http.get<Entry>('/student/sections/' + id)).data;
    },
    async official(termId: number) {
      return (await http.get<Entry[]>('/student/enrollments', { params: { termId } })).data;
    },
    async history(termId: number) {
      return (await http.get<EventRow[]>('/student/enrollment-history', { params: { termId } }))
        .data;
    },
    async notices(termId: number) {
      return (await http.get<Notice[]>('/student/notices', { params: { termId } })).data;
    },
    async read(id: number) {
      await http.put('/student/notices/' + id + '/read');
    },
    async gaps(termId: number) {
      return (await http.get<Gap[]>('/student/enrollment-gaps', { params: { termId } })).data;
    },
    async recommendations(termId: number) {
      return (
        await http.get<RecommendationResponse>('/student/recommendations', {
          params: { termId },
        })
      ).data;
    },
    async filters(termId: number) {
      return (await http.get<FilterOptions>('/student/section-filters', { params: { termId } }))
        .data;
    },
    async submit(id: number, active: boolean) {
      const url = '/student/enrollments/' + id;
      if (active) await http.put(url);
      else await http.delete(url);
    },
    async receipt(id: number) {
      return (
        await http.get<{ active: boolean; source: Source | null }>('/student/enrollments/' + id)
      ).data;
    },
  };
}
