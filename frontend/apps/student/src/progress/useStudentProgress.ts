import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import { usePortal } from '@cms/shared';
import { progressApi, useProgressQuery, type CategoryProgress } from '@cms/shared/progress';

export type RecordFilter = 'all' | 'counted' | 'zero' | 'unmatched';

const ZERO = ['REPEAT', 'CAP_REACHED', 'CONDITION_ONLY'];

export function useStudentProgress() {
  const { api, termId } = usePortal();
  const query = useProgressQuery(termId, progressApi(api).overview);
  const selectedCategory = ref<number | null>(null);
  const historyId = ref<number | null>(null);
  const recordFilter = ref<RecordFilter>('all');
  const tab = ref('plan');
  watch(termId, () => {
    selectedCategory.value = null;
    historyId.value = null;
    recordFilter.value = 'all';
  });
  function onSynced() {
    void query.reload();
  }
  onMounted(() => window.addEventListener('cms:school-sync-updated', onSynced));
  onUnmounted(() => window.removeEventListener('cms:school-sync-updated', onSynced));
  const orderedCategories = computed(() => {
    const list = query.data.value?.categories ?? [];
    const children = new Map<number | null, CategoryProgress[]>();
    for (const category of list) {
      const key = category.parentId;
      const bucket = children.get(key) ?? [];
      bucket.push(category);
      children.set(key, bucket);
    }
    const out: CategoryProgress[] = [];
    const walk = (parent: number | null) => {
      for (const category of children.get(parent) ?? []) {
        out.push(category);
        walk(category.id);
      }
    };
    walk(null);
    return out;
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
    return overview.confirmed.filter((r) => {
      if (current && (r.categoryId === null || !descendants.has(r.categoryId))) return false;
      switch (recordFilter.value) {
        case 'counted':
          return r.contributionStatus === 'COUNTED';
        case 'zero':
          return ZERO.includes(r.contributionStatus);
        case 'unmatched':
          return r.contributionStatus === 'UNMATCHED_RULE';
        default:
          return true;
      }
    });
  });
  const zeroContribution = computed(
    () =>
      query.data.value?.confirmed.filter((r) => ZERO.includes(r.contributionStatus)).length ?? 0,
  );
  const studyingCount = computed(
    () => query.data.value?.categories.filter((c) => c.studyingRequired.length).length ?? 0,
  );
  function drill(id: number, filter: RecordFilter = 'all') {
    selectedCategory.value = id;
    recordFilter.value = filter;
    tab.value = 'results';
  }
  function filterRecords(filter: RecordFilter) {
    selectedCategory.value = null;
    recordFilter.value = filter;
    tab.value = 'results';
  }
  return {
    ...query,
    termId,
    selectedCategory,
    historyId,
    recordFilter,
    tab,
    orderedCategories,
    records,
    zeroContribution,
    studyingCount,
    drill,
    filterRecords,
  };
}
