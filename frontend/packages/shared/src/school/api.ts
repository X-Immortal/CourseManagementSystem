import type { AxiosInstance } from 'axios';

export interface StartSyncResponse {
  runId: number;
  status: string;
  sourceMode: 'LIVE' | 'FIXTURE';
  authStartUrl: string | null;
}

export interface SourceStatus {
  key: string;
  label: string;
  status: 'ok' | 'partial' | 'error';
  count: number;
  detail: string;
}

export interface SyncRunView {
  runId: number;
  status: 'PENDING_AUTH' | 'RUNNING' | 'APPLIED' | 'PARTIAL' | 'FAILED';
  sourceMode: 'LIVE' | 'FIXTURE';
  currentTermCode: string | null;
  catalogTermCode: string | null;
  termPublished: boolean;
  sources: SourceStatus[];
  errorMessage: string | null;
  createdAt: string;
  finishedAt: string | null;
}

export interface SyncStatusView {
  dataMode: 'LOCAL_DEMO' | 'SCHOOL_SNAPSHOT';
  sourceMode: 'LIVE' | 'FIXTURE';
  activeRunId: number | null;
  currentTermId: number | null;
  currentTermCode: string | null;
  catalogTermCode: string | null;
  termPublished: boolean;
  syncedAt: string | null;
  profileSummary: Record<string, unknown>;
  sources: SourceStatus[];
}

export function schoolSyncApi(http: AxiosInstance) {
  return {
    async start(): Promise<StartSyncResponse> {
      return (await http.post<StartSyncResponse>('/student/school-sync/start')).data;
    },
    async run(runId: number): Promise<SyncRunView> {
      return (await http.get<SyncRunView>(`/student/school-sync/runs/${runId}`)).data;
    },
    async status(): Promise<SyncStatusView> {
      return (await http.get<SyncStatusView>('/student/school-sync/status')).data;
    },
    async clear(): Promise<void> {
      await http.delete('/student/school-sync/snapshot');
    },
  };
}
