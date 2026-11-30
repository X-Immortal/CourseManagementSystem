import { ref, shallowRef, watch, type Ref } from 'vue';
import { ElMessage } from 'element-plus';
import { apiErrorMessage, usePortal } from '@cms/shared';

export function useTeachingQuery<K, T>(
  key: Readonly<Ref<K | null>>,
  load: (value: NonNullable<K>) => Promise<T>,
) {
  const data = shallowRef<T | null>(null);
  const error = ref('');
  const loading = ref(false);
  let request = 0;
  async function reload() {
    const value = key.value;
    const current = ++request;
    error.value = '';
    loading.value = value != null;
    if (value == null) return;
    try {
      const result = await load(value);
      if (current === request) data.value = result;
    } catch (cause) {
      if (current === request) error.value = apiErrorMessage(cause);
    } finally {
      if (current === request) loading.value = false;
    }
  }
  watch(
    key,
    () => {
      data.value = null;
      void reload();
    },
    { immediate: true },
  );
  return { data, error, loading, reload };
}

export function useTeachingAction() {
  const { refreshContext } = usePortal();
  const busy = ref(false);
  const failure = ref('');
  async function run(work: () => Promise<void>, message: string) {
    if (busy.value) return;
    busy.value = true;
    failure.value = '';
    try {
      await work();
      ElMessage.success(message);
      void refreshContext();
    } catch (cause) {
      failure.value = apiErrorMessage(cause);
    } finally {
      busy.value = false;
    }
  }
  return { busy, failure, run };
}
