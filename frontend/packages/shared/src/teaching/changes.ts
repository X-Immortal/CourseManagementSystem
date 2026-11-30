import type { AxiosInstance } from 'axios';
export type ChangeKind = 'CANCEL' | 'MOVE' | 'ROOM';
export type ChangeStatus = 'PENDING' | 'PUBLISHED' | 'REJECTED' | 'WITHDRAWN';
export const changeKind = { CANCEL: '停课', MOVE: '调课', ROOM: '改教室' };
export const changeStatus = {
  PENDING: '待审批',
  PUBLISHED: '已发布',
  REJECTED: '已驳回',
  WITHDRAWN: '已撤回',
};
export interface Lesson {
  sectionId: number;
  meetingId: number;
  courseName: string;
  classCode: string;
  teacher: string;
  campus: string;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  room: string;
  weeks: number[];
  students: number;
}
export interface ChangeItem {
  id: number;
  sectionId: number;
  meetingId: number;
  courseName: string;
  classCode: string;
  teacher: string;
  weeks: number[];
  kind: ChangeKind;
  status: ChangeStatus;
  originalWeekday: number;
  originalFirstPeriod: number;
  originalLastPeriod: number;
  originalRoom: string;
  newWeekday: number | null;
  newFirstPeriod: number | null;
  newLastPeriod: number | null;
  newRoom: string | null;
  reason: string;
  decisionNote: string | null;
  proposedAt: string;
}
export interface ChangeRequest {
  meetingId: number;
  weeks: number[];
  kind: ChangeKind;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  room: string;
  reason: string;
}
export function changeApi(api: AxiosInstance, role: 'admin' | 'teacher') {
  return {
    board: async (termId: number) =>
      (
        await api.get<{ lessons: Lesson[]; changes: ChangeItem[] }>('/' + role + '/changes', {
          params: { termId },
        })
      ).data,
    submit: (form: ChangeRequest) => api.post('/' + role + '/changes', form),
    review: (id: number, approve: boolean, note: string) =>
      api.post('/admin/changes/' + id + '/decision', { approve, note }),
  };
}
