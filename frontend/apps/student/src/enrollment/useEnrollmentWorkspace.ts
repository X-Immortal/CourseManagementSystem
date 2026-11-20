import { studentAuthModule } from '@/router';
import { computed, ref, shallowRef, watch } from 'vue';
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router';
import { ApiClientError, toApiClientError } from '@cms/shared';
import { dropSection, enrollSection, fetchTerms, fetchWorkspace } from './api';
import { formatClock, isEnrolled, resolveCurrentWeek, resolveWeekCount } from './schedule';
import type { EnrollmentAction, Entry, Term, Workspace } from './types';

export interface ActionFeedback {
  tone: 'success' | 'error' | 'warning' | 'info';
  title: string;
  detail?: string;
  sectionId?: number;
}

/** 未收到明确回执的选退请求；须由学生显式核对，不自动重发。 */
export interface PendingVerification {
  termId: number;
  sectionId: number;
  action: EnrollmentAction;
  label: string;
  submittedAt: string;
}

export type SubmitOutcome = 'success' | 'rejected' | 'unverified' | 'skipped';

const VERIFICATION_STORAGE_KEY = 'cms.student.enrollment.unverified';
const ACTION_LABEL: Record<EnrollmentAction, string> = { enroll: '选课', drop: '退课' };

function readStoredVerifications(key: string): PendingVerification[] {
  try {
    const raw = sessionStorage.getItem(key);
    const parsed: unknown = raw ? JSON.parse(raw) : [];
    return Array.isArray(parsed) ? (parsed as PendingVerification[]) : [];
  } catch {
    return [];
  }
}

function firstQueryValue(value: unknown): string | undefined {
  const raw = Array.isArray(value) ? value[0] : value;
  return typeof raw === 'string' ? raw : undefined;
}

function isIndeterminate(error: ApiClientError): boolean {
  if (error.isNetworkError || error.status === undefined) return true;
  return error.status === 502 || error.status === 503 || error.status === 504;
}

export function sectionLabel(entry: Entry): string {
  return `《${entry.section.name}》${entry.section.classCode} 班`;
}

function latestOf(terms: readonly Term[]): Term | undefined {
  return [...terms].sort((a, b) => {
    const byStart = (b.startsOn ?? '').localeCompare(a.startsOn ?? '');
    return byStart !== 0 ? byStart : b.id - a.id;
  })[0];
}

export function useEnrollmentWorkspace() {
  const route = useRoute();
  const router = useRouter();

  const terms = ref<Term[]>([]);
  const termsLoading = ref(false);
  const termsError = ref<string | null>(null);

  const workspace = shallowRef<Workspace | null>(null);
  const loading = ref(false);
  const loadError = ref<string | null>(null);

  const submitting = ref<Partial<Record<number, EnrollmentAction>>>({});
  const storageKey = VERIFICATION_STORAGE_KEY + '.' + studentAuthModule.useAuthStore().user?.id;
  const verifications = ref<PendingVerification[]>(readStoredVerifications(storageKey));
  const verifying = ref<number | null>(null);
  const feedback = ref<ActionFeedback | null>(null);

  const queryTermId = computed<number | null>(() => {
    const value = Number(firstQueryValue(route.query.termId));
    return Number.isInteger(value) && value > 0 ? value : null;
  });

  const termId = computed<number | null>(
    () => queryTermId.value ?? latestOf(terms.value)?.id ?? null,
  );
  const term = computed(() => terms.value.find((item) => item.id === termId.value));
  const termName = computed(
    () => term.value?.name ?? (termId.value ? `学期 #${termId.value}` : ''),
  );
  const sortedTerms = computed(() =>
    [...terms.value].sort(
      (a, b) => (b.startsOn ?? '').localeCompare(a.startsOn ?? '') || b.id - a.id,
    ),
  );

  const entries = computed<Entry[]>(() => workspace.value?.entries ?? []);
  const enrolled = computed(() => entries.value.filter(isEnrolled));
  const entryById = computed(
    () => new Map(entries.value.map((entry) => [entry.section.id, entry])),
  );
  const notices = computed(() => workspace.value?.notices ?? []);
  const weekCount = computed(() => resolveWeekCount(term.value, entries.value));
  const currentWeek = computed(() => resolveCurrentWeek(term.value, weekCount.value));
  const termVerifications = computed(() =>
    verifications.value.filter((item) => item.termId === termId.value),
  );

  /** 补选窗口来自学期配置；后端在每个教学班上同步返回 opens/closes。 */
  const enrollmentWindow = computed(() => {
    const sample = entries.value[0]?.section;
    const opens = term.value?.enrollmentOpens ?? sample?.opens;
    const closes = term.value?.enrollmentCloses ?? sample?.closes;
    if (!opens || !closes) return null;
    const now = Date.now();
    const state =
      now < new Date(opens).getTime()
        ? 'upcoming'
        : now < new Date(closes).getTime()
          ? 'open'
          : 'closed';
    return { opens, closes, state } as const;
  });

  watch(
    verifications,
    (items) => {
      try {
        sessionStorage.setItem(storageKey, JSON.stringify(items));
      } catch {
        // 存储不可用时仅在当前页面内保留待核对状态。
      }
    },
    { deep: true },
  );

  async function loadTerms(): Promise<void> {
    termsLoading.value = true;
    termsError.value = null;
    try {
      terms.value = await fetchTerms();
    } catch (error) {
      termsError.value = toApiClientError(error).message;
    } finally {
      termsLoading.value = false;
    }
  }

  let requestSeq = 0;

  async function loadWorkspace(): Promise<Workspace | null> {
    const id = termId.value;
    if (id === null) return null;
    const seq = ++requestSeq;
    loading.value = true;
    loadError.value = null;
    try {
      const data = await fetchWorkspace(id);
      if (seq === requestSeq) workspace.value = data;
      return data;
    } catch (error) {
      if (seq === requestSeq) loadError.value = toApiClientError(error).message;
      return null;
    } finally {
      if (seq === requestSeq) loading.value = false;
    }
  }

  function selectTerm(id: number, resetKeys: readonly string[] = []): void {
    const query: LocationQueryRaw = { ...route.query, termId: String(id) };
    for (const key of resetKeys) delete query[key];
    feedback.value = null;
    void router.replace({ query });
  }

  function enrolledIn(data: Workspace, sectionId: number): boolean | null {
    const entry = data.entries.find((item) => item.section.id === sectionId);
    return entry ? entry.section.source !== null : null;
  }

  function addVerification(entry: Entry, action: EnrollmentAction): void {
    if (termId.value === null) return;
    verifications.value = [
      ...verifications.value.filter((item) => item.sectionId !== entry.section.id),
      {
        termId: termId.value,
        sectionId: entry.section.id,
        action,
        label: sectionLabel(entry),
        submittedAt: new Date().toISOString(),
      },
    ];
  }

  function pendingVerification(sectionId: number): PendingVerification | undefined {
    return termVerifications.value.find((item) => item.sectionId === sectionId);
  }

  async function submit(action: EnrollmentAction, entry: Entry): Promise<SubmitOutcome> {
    const id = entry.section.id;
    if (submitting.value[id] || pendingVerification(id)) return 'skipped';
    submitting.value = { ...submitting.value, [id]: action };
    const label = sectionLabel(entry);
    const verb = ACTION_LABEL[action];

    try {
      await (action === 'enroll' ? enrollSection(id) : dropSection(id));
      const fresh = await loadWorkspace();
      const nowEnrolled = fresh ? enrolledIn(fresh, id) : null;
      const expected = action === 'enroll';
      if (nowEnrolled === expected) {
        feedback.value = {
          tone: 'success',
          title: action === 'enroll' ? `已选入${label}` : `已退选${label}`,
          detail:
            action === 'enroll'
              ? `已与服务端正式课表核对一致（${formatClock(fresh?.checkedAt)}），课表已同步。`
              : `已与服务端正式课表核对一致（${formatClock(fresh?.checkedAt)}），名额已释放。`,
          sectionId: id,
        };
      } else {
        addVerification(entry, action);
        feedback.value = {
          tone: 'warning',
          title: `${verb}请求已受理，但正式结果尚未核对一致`,
          detail: '请使用“核对结果”重新查询服务端正式课表后再决定下一步。',
          sectionId: id,
        };
      }
      return 'success';
    } catch (error) {
      const apiError = toApiClientError(error);
      if (isIndeterminate(apiError)) {
        addVerification(entry, action);
        feedback.value = {
          tone: 'warning',
          title: `${verb}结果待核对：${label}`,
          detail: `未收到明确回执（${apiError.message}）。系统不会自动重发，请先核对服务端正式结果。`,
          sectionId: id,
        };
        return 'unverified';
      }
      feedback.value = {
        tone: 'error',
        title: `${verb}未成功：${label}`,
        detail: apiError.message,
        sectionId: id,
      };
      // 名额或规则可能已被他人操作改变，刷新后列表与预览反映最新状态。
      void loadWorkspace();
      return 'rejected';
    } finally {
      const next = { ...submitting.value };
      delete next[id];
      submitting.value = next;
    }
  }

  async function verify(item: PendingVerification): Promise<void> {
    verifying.value = item.sectionId;
    try {
      const fresh = await loadWorkspace();
      const nowEnrolled = fresh ? enrolledIn(fresh, item.sectionId) : null;
      if (nowEnrolled === null) {
        feedback.value = {
          tone: 'error',
          title: `核对失败：${item.label}`,
          detail: loadError.value ?? '未能取得该教学班的正式状态，请稍后再次核对。',
          sectionId: item.sectionId,
        };
        return;
      }
      verifications.value = verifications.value.filter(
        (pending) => !(pending.termId === item.termId && pending.sectionId === item.sectionId),
      );
      const succeeded = item.action === 'enroll' ? nowEnrolled : !nowEnrolled;
      feedback.value = succeeded
        ? {
            tone: 'success',
            title: `核对完成：${ACTION_LABEL[item.action]}已生效`,
            detail:
              item.action === 'enroll'
                ? `${item.label}已在正式课表中。`
                : `${item.label}已从正式课表移除。`,
            sectionId: item.sectionId,
          }
        : {
            tone: 'info',
            title: `核对完成：${ACTION_LABEL[item.action]}未生效`,
            detail:
              item.action === 'enroll'
                ? `${item.label}未选入。确认余量与规则后可重新提交。`
                : `${item.label}仍在正式课表中，可重新退选。`,
            sectionId: item.sectionId,
          };
    } finally {
      verifying.value = null;
    }
  }

  void loadTerms();
  watch(
    termId,
    (id, previous) => {
      if (id === null) return;
      if (previous !== undefined && previous !== id) workspace.value = null;
      void loadWorkspace();
    },
    { immediate: true },
  );

  return {
    terms: sortedTerms,
    termsLoading,
    termsError,
    termId,
    term,
    termName,
    workspace,
    loading,
    loadError,
    entries,
    enrolled,
    entryById,
    notices,
    weekCount,
    currentWeek,
    enrollmentWindow,
    submitting,
    verifications: termVerifications,
    verifying,
    feedback,
    loadTerms,
    loadWorkspace,
    selectTerm,
    submit,
    verify,
    pendingVerification,
  };
}

export type EnrollmentWorkspace = ReturnType<typeof useEnrollmentWorkspace>;
