import { computed, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import { progressApi, useProgressQuery } from '@cms/shared/progress';

export function useStudentProgress() {
  const { api, termId } = usePortal();
  const query = useProgressQuery(termId, progressApi(api).overview);
  const selectedCategory = ref<number | null>(null);
  const historyId = ref<number | null>(null);
  const recordFilter = ref<'all' | 'pending'>('all');
  const tab = ref('plan');
  watch(termId, () => {
    selectedCategory.value = null;
    historyId.value = null;
  });
  const records = computed(() => {
    const overview = query.data.value;
    if (!overview) return [];
    const current = overview.categories.find((c) => c.id === selectedCategory.value);
    const descendants = new Set<number>();
    if (current) {
      descendants.add(current.id);
      for (const c of overview.categories)
        if (c.parentId !== null && descendants.has(c.parentId)) descendants.add(c.id);
    }
    return overview.confirmed.filter(
      (r) =>
        (!current || (r.categoryId !== null && descendants.has(r.categoryId))) &&
        (recordFilter.value === 'all' || !['COUNTED', 'FAILED'].includes(r.recognition)),
    );
  });
  function drill(id: number) {
    selectedCategory.value = id;
    recordFilter.value = 'all';
    tab.value = 'results';
  }
  return { ...query, termId, selectedCategory, historyId, recordFilter, tab, records, drill };
}
