import { computed, inject, provide, ref, watch, type InjectionKey } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { apiErrorMessage } from '../http/client';
import type { PortalAuthModule } from '../stores/auth';

export interface PortalTerm {
  id: number;
  name: string;
  startsOn: string;
  weekCount: number;
  enrollmentOpens?: string;
  enrollmentCloses?: string;
}

interface WorkspaceContext {
  termId: number;
  termName: string;
  program: string | null;
  changes: number;
  results: number;
}

function createPortalState(auth: PortalAuthModule) {
  const route = useRoute();
  const router = useRouter();
  const session = auth.useAuthStore();
  const api = auth.apiClient;
  const terms = ref<PortalTerm[]>([]);
  const termsError = ref('');
  const loadingTerms = ref(true);
  const context = ref<WorkspaceContext | null>(null);
  const contextError = ref('');
  let contextRequest = 0;
  let termsRequest = 0;

  const termId = computed(() => {
    if (auth.portalDescriptor.key === 'student') {
      return terms.value[0]?.id ?? null;
    }
    const requested = Number(route.query.termId);
    return terms.value.find((t) => t.id === requested)?.id ?? terms.value[0]?.id ?? null;
  });

  async function selectTerm(id: number) {
    if (terms.value.some((t) => t.id === id) && route.query.termId !== String(id)) {
      await router.replace({
        path: route.path,
        query: { ...route.query, termId: String(id) },
        hash: route.hash,
      });
    }
  }

  async function reloadTerms() {
    const request = ++termsRequest;
    loadingTerms.value = true;
    termsError.value = '';
    try {
      const { data } = await api.get<PortalTerm[]>('/terms');
      if (request === termsRequest) terms.value = data;
    } catch (error) {
      if (request === termsRequest) termsError.value = apiErrorMessage(error);
    } finally {
      if (request === termsRequest) loadingTerms.value = false;
    }
  }

  async function refreshContext() {
    const request = ++contextRequest;
    const id = termId.value;
    contextError.value = '';
    if (id === null) return;
    try {
      const { data } = await api.get<WorkspaceContext>('/workspace-context', {
        params: { termId: id },
      });
      if (request === contextRequest) context.value = data;
    } catch (error) {
      if (request === contextRequest) contextError.value = apiErrorMessage(error);
    }
  }

  watch([termId, () => route.query.termId], () => {
    if (termId.value !== null) void selectTerm(termId.value);
  });
  watch(termId, () => {
    context.value = null;
    void refreshContext();
  });
  void reloadTerms();
  return {
    api,
    role: auth.portalDescriptor.key,
    user: computed(() => session.user),
    terms,
    termId,
    selectTerm,
    reloadTerms,
    loadingTerms,
    termsError,
    context,
    refreshContext,
    contextError,
  };
}

type PortalState = ReturnType<typeof createPortalState>;
const portalKey: InjectionKey<PortalState> = Symbol('portal');

export function providePortal(auth: PortalAuthModule) {
  const state = createPortalState(auth);
  provide(portalKey, state);
  return state;
}

export function usePortal(): PortalState {
  const state = inject(portalKey);
  if (!state) throw new Error('当前页面缺少工作区上下文');
  return state;
}
