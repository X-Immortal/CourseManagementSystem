import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { apiErrorMessage, toApiClientError, usePortal } from '@cms/shared';
import { enrollmentApi } from './api';
import { blankFilters, defaultSubTabFor, filtersFromQuery, queryFromFilters } from './filters';
import type {
  Entry,
  FilterOptions,
  Gap,
  GapShortcut,
  Reason,
  RecommendationResponse,
  Search,
  SectionSubTab,
  SectionTab,
  SortMode,
} from './types';
interface Pending {
  user: number;
  term: number;
  section: number;
  active: boolean;
  name: string;
}

export function useEnrollment() {
  const { api, user, terms, termId, reloadTerms, refreshContext } = usePortal();
  const client = enrollmentApi(api),
    route = useRoute(),
    router = useRouter();
  const term = computed(() => terms.value.find((t) => t.id === termId.value));
  const filters = reactive<Search>(blankFilters()),
    items = ref<Entry[]>([]),
    official = ref<Entry[]>([]),
    gaps = ref<Gap[]>([]),
    filterOptions = ref<FilterOptions>({ campuses: [], departments: [], categories: [] }),
    recommendations = ref<RecommendationResponse>({
      gapShortcuts: [],
      items: [],
      unavailableGaps: [],
    }),
    tabCounts = ref<Record<string, number>>({}),
    subTabCounts = ref<Record<string, number>>({});
  const page = computed(() => Math.max(1, Math.trunc(Number(route.query.page) || 1))),
    size = 8,
    total = ref(0);
  const error = ref(''),
    supportError = ref(''),
    loading = ref(false),
    supportLoading = ref(false);
  const selected = ref<Entry[]>([]),
    detail = ref<Entry | null>(null),
    confirm = ref<Entry | null>(null),
    compare = ref(false);
  const rejected = ref<Reason[]>([]);
  const notice = ref(''),
    actionError = ref(''),
    working = ref(false),
    checking = ref(false),
    pending = ref<Pending | null>(null);
  let searchRequest = 0,
    supportRequest = 0,
    detailRequest = 0;
  const storageKey = (id: number) => 'cms.enrollment.pending.' + id;
  watch(
    () => user.value?.id,
    (id) => {
      pending.value = null;
      if (!id) return;
      const value = sessionStorage.getItem(storageKey(id));
      if (value) {
        try {
          const record = JSON.parse(value) as Pending;
          if (
            record.user === id &&
            Number.isInteger(record.section) &&
            typeof record.active === 'boolean'
          )
            pending.value = record;
        } catch {
          sessionStorage.removeItem(storageKey(id));
        }
      }
    },
    { immediate: true },
  );
  async function search() {
    const id = termId.value,
      request = ++searchRequest;
    if (id === null) return;
    const query = filtersFromQuery(route.query);
    const shouldAutoRoute =
      !route.query.tab && (Boolean(query.categoryId) || Boolean(query.courseId));
    Object.assign(filters, query);
    loading.value = true;
    error.value = '';
    try {
      const data = await client.search(id, query, page.value, size, {
        autoRoute: shouldAutoRoute,
      });
      if (request !== searchRequest) return;
      tabCounts.value = data.tabCounts ?? {};
      subTabCounts.value = data.subTabCounts ?? {};
      if (shouldAutoRoute && data.resolvedTab) {
        const nextFilters: Search = {
          ...query,
          tab: data.resolvedTab,
          subTab: data.resolvedSubTab ?? defaultSubTabFor(data.resolvedTab),
        };
        const nextQuery = queryFromFilters(route.query, nextFilters);
        nextQuery.tab = data.resolvedTab;
        if (nextFilters.subTab) nextQuery.subTab = nextFilters.subTab;
        await router.replace({ path: route.path, query: nextQuery });
        return;
      }
      const last = Math.max(1, Math.ceil(data.total / size));
      if (page.value > last) {
        await setPage(last);
        return;
      }
      items.value = data.items;
      total.value = data.total;
    } catch (e) {
      if (request === searchRequest) {
        error.value = apiErrorMessage(e);
        items.value = [];
        total.value = 0;
      }
    } finally {
      if (request === searchRequest) loading.value = false;
    }
  }
  async function support() {
    const id = termId.value,
      request = ++supportRequest;
    if (id === null) return;
    supportLoading.value = true;
    supportError.value = '';
    try {
      const [refs, opts, options, rec] = await Promise.all([
        client.official(id),
        client.gaps(id),
        client.filters(id),
        client
          .recommendations(id)
          .catch(() => ({ gapShortcuts: [], items: [], unavailableGaps: [] })),
      ]);
      if (request === supportRequest) {
        official.value = refs;
        gaps.value = opts;
        filterOptions.value = options;
        recommendations.value = {
          gapShortcuts: rec.gapShortcuts ?? [],
          items: rec.items ?? [],
          unavailableGaps: rec.unavailableGaps ?? [],
        };
      }
    } catch (e) {
      if (request === supportRequest) supportError.value = apiErrorMessage(e);
    } finally {
      if (request === supportRequest) supportLoading.value = false;
    }
  }
  async function apply(clear = false) {
    const query = queryFromFilters(route.query, filters, clear);
    if (router.resolve({ path: route.path, query }).fullPath === route.fullPath) await search();
    else await router.replace({ path: route.path, query });
  }
  async function selectTab(tab: SectionTab, keepSearch = false) {
    filters.tab = tab;
    filters.subTab = defaultSubTabFor(tab);
    if (!keepSearch) {
      filters.categoryId = '';
      filters.courseId = '';
    }
    const query = queryFromFilters(route.query, filters);
    if (tab === 'MAJOR' && !route.query.tab) {
      // Explicit click stays clean on default tab
      delete query.tab;
    }
    if (router.resolve({ path: route.path, query }).fullPath === route.fullPath) await search();
    else await router.replace({ path: route.path, query });
  }
  async function selectSubTab(subTab: SectionSubTab) {
    filters.subTab = subTab;
    filters.categoryId = '';
    filters.courseId = '';
    await apply();
  }
  async function selectSort(sort: SortMode) {
    filters.sort = sort;
    await apply();
  }
  async function jumpToGap(shortcut: GapShortcut) {
    const next = blankFilters(shortcut.tab, shortcut.subTab ?? undefined);
    next.sort = filters.sort;
    if (shortcut.categoryId) next.categoryId = String(shortcut.categoryId);
    Object.assign(filters, next);
    const query = queryFromFilters(route.query, filters);
    query.tab = shortcut.tab;
    if (next.subTab) query.subTab = next.subTab;
    if (router.resolve({ path: route.path, query }).fullPath === route.fullPath) await search();
    else await router.replace({ path: route.path, query });
  }
  async function setPage(next: number) {
    await router.replace({ path: route.path, query: { ...route.query, page: String(next) } });
  }
  watch(
    [termId, () => route.fullPath],
    () => {
      void search();
    },
    { immediate: true },
  );
  watch(
    termId,
    () => {
      ++detailRequest;
      detail.value = null;
      confirm.value = null;
      selected.value = [];
      compare.value = false;
      official.value = [];
      gaps.value = [];
      filterOptions.value = { campuses: [], departments: [], categories: [] };
      recommendations.value = { gapShortcuts: [], items: [], unavailableGaps: [] };
      tabCounts.value = {};
      subTabCounts.value = {};
      actionError.value = '';
      rejected.value = [];
      notice.value = '';
      void support();
    },
    { immediate: true },
  );
  async function reload() {
    await Promise.all([search(), support(), refreshContext()]);
  }
  async function open(id: number, mode: 'detail' | 'confirm') {
    const request = ++detailRequest;
    actionError.value = '';
    rejected.value = [];
    try {
      const data = await client.detail(id);
      if (request !== detailRequest || data.section.termId !== termId.value) return;
      if (mode === 'detail') detail.value = data;
      else confirm.value = data;
    } catch (e) {
      if (request === detailRequest) actionError.value = apiErrorMessage(e);
    }
  }
  function pick(entry: Entry) {
    const id = entry.section.id;
    selected.value = selected.value.some((e) => e.section.id === id)
      ? selected.value.filter((e) => e.section.id !== id)
      : [...selected.value, entry];
  }
  function clearPending(p: Pending) {
    sessionStorage.removeItem(storageKey(p.user));
    if (pending.value?.user === p.user) pending.value = null;
  }
  async function submit() {
    const entry = confirm.value,
      id = user.value?.id;
    if (!entry || !id || working.value || pending.value) return;
    const p: Pending = {
      user: id,
      section: entry.section.id,
      name: entry.section.name,
      term: entry.section.termId,
      active: !entry.section.source,
    };
    working.value = true;
    actionError.value = '';
    rejected.value = [];
    notice.value = '';
    sessionStorage.setItem(storageKey(id), JSON.stringify(p));
    pending.value = p;
    try {
      await client.submit(p.section, p.active);
      clearPending(p);
      confirm.value = null;
      detail.value = null;
      notice.value = p.name + (p.active ? '已加入正式课表' : '已退选');
      selected.value = selected.value.filter((e) => e.section.id !== p.section);
    } catch (e) {
      const err = toApiClientError(e);
      confirm.value = null;
      if (err.isNetworkError || (err.status ?? 0) >= 500)
        actionError.value = '提交回执未收到，请核对正式选课结果。';
      else {
        clearPending(p);
        const reasons = err.problemDetail?.reasons;
        rejected.value = Array.isArray(reasons)
          ? reasons.filter(
              (r): r is Reason => r && typeof r.kind === 'string' && typeof r.message === 'string',
            )
          : [];
        actionError.value = rejected.value.length ? '提交时未满足以下条件' : err.message;
      }
    } finally {
      working.value = false;
      await reload();
    }
  }
  async function reconcile() {
    const p = pending.value;
    if (!p || working.value || checking.value) return;
    checking.value = true;
    actionError.value = '';
    rejected.value = [];
    try {
      const result = await client.receipt(p.section);
      clearPending(p);
      detail.value = null;
      confirm.value = null;
      notice.value = `已核对「${p.name}」：${result.active ? '当前已正式选入' : '当前未选入'}。`;
      await reload();
    } catch (e) {
      actionError.value = apiErrorMessage(e);
    } finally {
      checking.value = false;
    }
  }
  function online() {
    if (termId.value === null) void reloadTerms();
    else void reload();
  }
  onMounted(() => window.addEventListener('online', online));
  function onSynced() {
    void search();
    void support();
  }
  onMounted(() => window.addEventListener('cms:school-sync-updated', onSynced));
  onUnmounted(() => {
    ++searchRequest;
    ++supportRequest;
    ++detailRequest;
    window.removeEventListener('online', online);
    window.removeEventListener('cms:school-sync-updated', onSynced);
  });
  return {
    term,
    termId,
    filters,
    items,
    official,
    gaps,
    filterOptions,
    recommendations,
    tabCounts,
    subTabCounts,
    page,
    size,
    total,
    error,
    supportError,
    loading,
    supportLoading,
    selected,
    detail,
    confirm,
    compare,
    notice,
    actionError,
    rejected,
    working,
    checking,
    pending,
    search,
    support,
    apply,
    selectTab,
    selectSubTab,
    selectSort,
    jumpToGap,
    setPage,
    open,
    pick,
    submit,
    reconcile,
  };
}
