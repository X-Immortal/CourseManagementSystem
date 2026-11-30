import type { AxiosInstance } from 'axios';
import type { PortalTerm } from '@cms/shared';

export type Status = 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'CANCELLED';
export type TimeKind = 'FIXED' | 'FLEXIBLE' | 'UNSCHEDULED';
export const statusText = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  CLOSED: '已结选',
  CANCELLED: '已停开',
};
export const timeText = { FIXED: '固定课时', FLEXIBLE: '自由时间', UNSCHEDULED: '时间待确认' };
export interface Term extends PortalTerm {
  enrollmentOpens: string;
  enrollmentCloses: string;
}
export interface Course {
  id: number;
  code: string;
  name: string;
  credits: number;
  department: string;
  category: string;
  description: string;
}
export interface Teacher {
  id: number;
  name: string;
}
export interface Meeting {
  id?: number;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  weeks: number[];
  room: string;
}
export interface Rules {
  capacity: number;
  requiredMajor: string | null;
  requiredYear: number | null;
  addDeadline: string | null;
  dropDeadline: string | null;
}
export interface Section extends Rules {
  id: number;
  courseId: number;
  code: string;
  name: string;
  credits: number;
  description: string;
  department: string;
  category: string;
  termId: number;
  termName: string;
  teacherId: number;
  teacher: string;
  classCode: string;
  campus: string;
  enrolled: number;
  timeKind: TimeKind;
  status: Status;
  syllabus: string;
  assessment: string;
  calendar: string;
  contentUpdatedAt: string | null;
}
export interface Details {
  section: Section;
  meetings: Meeting[];
  effective: Meeting[];
}
export interface Conflict {
  name: string;
  classCode: string;
  week: number;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  room: string;
  teacherConflict: boolean;
  roomConflict: boolean;
}
export interface Preview {
  details: Details;
  term: Term;
  conflicts: Conflict[];
}
export interface Student {
  id: number;
  username: string;
  name: string;
  major: string;
  entryYear: number;
  source: 'SELF' | 'ASSIGNED' | 'REQUIRED';
}
export interface Draft {
  termId: number;
  courseId: number;
  teacherId: number;
  classCode: string;
  campus: string;
  timeKind: TimeKind;
  rules: Rules;
  meetings: Meeting[];
}
export type Content = Pick<Section, 'syllabus' | 'calendar' | 'assessment'>;

export function catalogApi(api: AxiosInstance) {
  return {
    sections: async (role: 'admin' | 'teacher', termId: number) =>
      (await api.get<Section[]>('/' + role + '/sections', { params: { termId } })).data,
    details: async (role: 'admin' | 'teacher', id: number) =>
      (await api.get<Details>('/' + role + '/sections/' + id)).data,
    courses: async () => (await api.get<Course[]>('/admin/courses')).data,
    teachers: async () => (await api.get<Teacher[]>('/admin/teachers')).data,
    terms: async () => (await api.get<Term[]>('/terms')).data,
    saveCourse: async (id: number | null, data: Omit<Course, 'id'>) =>
      (
        await (id
          ? api.put<number>('/admin/courses/' + id, data)
          : api.post<number>('/admin/courses', data))
      ).data,
    saveTerm: async (id: number | null, data: Omit<Term, 'id'>) =>
      (
        await (id
          ? api.put<number>('/admin/terms/' + id, data)
          : api.post<number>('/admin/terms', data))
      ).data,
    saveDraft: async (id: number | null, data: Draft) =>
      (
        await (id
          ? api.put<number>('/admin/sections/' + id, data)
          : api.post<number>('/admin/sections', data))
      ).data,
    rules: (id: number, data: Rules) => api.put('/admin/sections/' + id + '/rules', data),
    preview: async (id: number) =>
      (await api.get<Preview>('/admin/sections/' + id + '/preview')).data,
    transition: (id: number, action: 'publish' | 'close' | 'cancel', reason?: string) =>
      api.post('/admin/sections/' + id + '/' + action, reason ? { reason } : undefined),
    roster: async (id: number) =>
      (await api.get<Student[]>('/teacher/sections/' + id + '/roster')).data,
    content: (id: number, data: Content) => api.put('/teacher/sections/' + id + '/content', data),
  };
}

export const weekday = (day: number) => '周' + '一二三四五六日'[day - 1];
export function meetingText(m: Meeting) {
  return (
    weekday(m.weekday) +
    ' 第' +
    m.firstPeriod +
    '–' +
    m.lastPeriod +
    '节 · ' +
    m.room +
    ' · 第' +
    weekText(m.weeks) +
    '周'
  );
}
export function weekText(weeks: number[]) {
  const ranges: string[] = [];
  let start: number | undefined;
  let end: number | undefined;
  for (const week of weeks) {
    if (end !== undefined && week !== end + 1) {
      ranges.push(start === end ? String(start) : start + '–' + end);
      start = undefined;
    }
    start ??= week;
    end = week;
  }
  if (start !== undefined) ranges.push(start === end ? String(start) : start + '–' + end);
  return ranges.join('、');
}
export function localDateTime(value: string | null) {
  if (!value) return '';
  const d = new Date(value);
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}
