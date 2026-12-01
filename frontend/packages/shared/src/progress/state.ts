import { ref, shallowRef, watch, type WatchSource } from 'vue';
import { apiErrorMessage } from '../http/client';

export function useProgressQuery<T, K>(key: WatchSource<K | null>, fetch: (id: K) => Promise<T>) {
  const data = shallowRef<T | null>(null);
  const error = ref('');
  const loading = ref(false);
  const revision = ref(0);
  let serial = 0;
  let previous: K | null | undefined;
  watch(
    [key, revision],
    async ([id]) => {
      const current = ++serial;
      if (previous !== id) data.value = null;
      previous = id;
      error.value = '';
      loading.value = id != null;
      if (id == null) return;
      try {
        const response = await fetch(id);
        if (current === serial) data.value = response;
      } catch (cause) {
        if (current === serial) error.value = apiErrorMessage(cause);
      } finally {
        if (current === serial) loading.value = false;
      }
    },
    { immediate: true },
  );
  return {
    data,
    error,
    loading,
    reload: () => {
      revision.value++;
    },
  };
}

export function useProgressAction() {
  const busy = ref(false);
  const error = ref('');
  const message = ref('');
  async function perform(label: string, action: () => Promise<unknown>) {
    if (busy.value) return false;
    busy.value = true;
    error.value = '';
    message.value = '';
    try {
      await action();
      message.value = label;
      return true;
    } catch (cause) {
      error.value = apiErrorMessage(cause);
      return false;
    } finally {
      busy.value = false;
    }
  }
  return { busy, error, message, perform };
}
