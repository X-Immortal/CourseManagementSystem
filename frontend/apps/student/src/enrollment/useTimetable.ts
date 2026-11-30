import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import { apiErrorMessage, usePortal } from '@cms/shared';
import { enrollmentApi } from './api';
import type { Entry, EventRow, Notice } from './types';

export function useTimetable() {
  const { api, termId, terms, reloadTerms, refreshContext } = usePortal(),
    client = enrollmentApi(api);
  const term = computed(() => terms.value.find((t) => t.id === termId.value));
  const official = ref<Entry[]>([]),
    notices = ref<Notice[]>([]),
    history = ref<EventRow[]>([]);
  const loading = ref(false),
    error = ref(''),
    noticeError = ref(''),
    marking = ref<number[]>([]);
  let request = 0;
  async function load() {
    const id = termId.value,
      seq = ++request;
    if (id === null) return;
    loading.value = true;
    error.value = '';
    noticeError.value = '';
    try {
      const [entries, changes, events] = await Promise.all([
        client.official(id),
        client.notices(id),
        client.history(id),
      ]);
      if (seq === request) {
        official.value = entries;
        notices.value = changes;
        history.value = events;
      }
    } catch (e) {
      if (seq === request) error.value = apiErrorMessage(e);
    } finally {
      if (seq === request) loading.value = false;
    }
  }
  async function read(notice: Notice) {
    if (marking.value.includes(notice.id)) return;
    const term = termId.value;
    marking.value.push(notice.id);
    noticeError.value = '';
    try {
      await client.read(notice.id);
      if (term === termId.value) {
        notices.value = notices.value.map((n) =>
          n.id === notice.id ? { ...n, unread: false } : n,
        );
        await refreshContext();
      }
    } catch (e) {
      if (term === termId.value) noticeError.value = apiErrorMessage(e);
    } finally {
      marking.value = marking.value.filter((id) => id !== notice.id);
    }
  }
  watch(
    termId,
    () => {
      official.value = [];
      history.value = [];
      notices.value = [];
      void load();
    },
    { immediate: true },
  );
  function online() {
    if (termId.value === null) void reloadTerms();
    else void load();
  }
  onMounted(() => window.addEventListener('online', online));
  onUnmounted(() => {
    ++request;
    window.removeEventListener('online', online);
  });
  return {
    term,
    termId,
    official,
    notices,
    history,
    load,
    read,
    loading,
    error,
    noticeError,
    marking,
  };
}
