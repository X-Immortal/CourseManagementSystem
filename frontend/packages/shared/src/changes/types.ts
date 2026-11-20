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
  weeks: string;
  students: number;
}
export type ChangeKind = 'CANCEL' | 'MOVE' | 'ROOM';
export type DecisionStatus = 'PENDING' | 'PUBLISHED' | 'REJECTED';
export interface Change {
  meetingId: number;
  sectionId: number;
  id: number;
  courseName: string;
  classCode: string;
  teacher: string;
  weeks: string;
  kind: ChangeKind;
  status: DecisionStatus;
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
  students: number;
}
export interface Board {
  lessons: Lesson[];
  changes: Change[];
}
export const weekdays = ['一', '二', '三', '四', '五', '六', '日'];
export const kinds = { CANCEL: '停课', MOVE: '调课', ROOM: '更换教室' } as const;
export const statuses = { PENDING: '待确认', PUBLISHED: '已发布', REJECTED: '已退回' } as const;
export function period(day: number, first: number, last: number, room: string) {
  return `周${weekdays[day - 1]} 第 ${first}–${last} 节 · ${room}`;
}
export function compactWeeks(input: string) {
  const weeks = input.split(',').map(Number);
  const ranges: string[] = [];
  for (let i = 0; i < weeks.length; i++) {
    const start = weeks[i]!;
    let end = start;
    while (weeks[i + 1] === end + 1) end = weeks[++i]!;
    ranges.push(start === end ? String(start) : `${start}–${end}`);
  }
  return ranges.join('、');
}
