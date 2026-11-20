import type {
  EnrollmentSource,
  Entry,
  Notice,
  NoticeKind,
  Overlap,
  SectionStatus,
  Slot,
  Term,
  TimeKind,
} from './types';

export const PERIOD_COUNT = 12;
export const DEFAULT_WEEK_COUNT = 18;

const WEEKDAY_LABELS = ['', '周一', '周二', '周三', '周四', '周五', '周六', '周日'];

export const TIME_KIND_LABEL: Record<TimeKind, string> = {
  FIXED: '固定时间',
  FLEXIBLE: '自由时间',
  UNSCHEDULED: '时间待确认',
};

export const SOURCE_LABEL: Record<EnrollmentSource, string> = {
  SELF: '自选',
  ASSIGNED: '指选',
};

export const SECTION_STATUS_LABEL: Record<SectionStatus, string> = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  CLOSED: '选课已结束',
  CANCELLED: '已停开',
};

export const NOTICE_KIND_LABEL: Record<NoticeKind, string> = {
  CANCEL: '停课',
  MOVE: '调课',
  ROOM: '改地点',
};

export function weekdayLabel(weekday: number): string {
  return WEEKDAY_LABELS[weekday] ?? `星期${weekday}`;
}

export function formatPeriods(first: number, last: number): string {
  return first === last ? `第 ${first} 节` : `${first}—${last} 节`;
}

export function formatTimeOfDay(weekday: number, first: number, last: number): string {
  return `${weekdayLabel(weekday)} ${formatPeriods(first, last)}`;
}

function formatRange(start: number, end: number): string {
  return start === end ? `${start}` : `${start}—${end}`;
}

/** 将周次集合压缩为“1—18 周”“2—18 双周”“3、7、11 周”等教务常用写法。 */
export function formatWeeks(weeks: readonly number[]): string {
  const sorted = [...new Set(weeks)].sort((a, b) => a - b);
  const first = sorted[0];
  if (first === undefined) return '无上课周';
  const last = sorted[sorted.length - 1];
  if (sorted.length === 1) return `第 ${first} 周`;
  const stepTwo = sorted.length >= 3 && sorted.every((w, i) => w === first + 2 * i);
  if (stepTwo) return `${first}—${last} ${first % 2 === 1 ? '单' : '双'}周`;

  const ranges: string[] = [];
  let start = first;
  let prev = first;
  for (const week of sorted.slice(1)) {
    if (week === prev + 1) {
      prev = week;
      continue;
    }
    ranges.push(formatRange(start, prev));
    start = week;
    prev = week;
  }
  ranges.push(formatRange(start, prev));
  return `${ranges.join('、')} 周`;
}

export function parseWeeks(value: string): number[] {
  return value
    .split(',')
    .map((part) => Number.parseInt(part.trim(), 10))
    .filter((week) => Number.isFinite(week));
}

/** 同一上课片段在同一时间位置上的连续周次集合。 */
export interface Segment {
  key: string;
  sectionId: number;
  meetingId: number;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  room: string;
  weeks: number[];
  changeId: number | null;
}

export function groupSlots(slots: readonly Slot[]): Segment[] {
  const map = new Map<string, Segment>();
  for (const slot of slots) {
    const key = [
      slot.sectionId,
      slot.meetingId,
      slot.weekday,
      slot.firstPeriod,
      slot.lastPeriod,
      slot.room,
      slot.changeId ?? 'base',
    ].join('|');
    const existing = map.get(key);
    if (existing) {
      existing.weeks.push(slot.week);
    } else {
      map.set(key, {
        key,
        sectionId: slot.sectionId,
        meetingId: slot.meetingId,
        weekday: slot.weekday,
        firstPeriod: slot.firstPeriod,
        lastPeriod: slot.lastPeriod,
        room: slot.room,
        weeks: [slot.week],
        changeId: slot.changeId,
      });
    }
  }
  return [...map.values()]
    .map((segment) => ({ ...segment, weeks: segment.weeks.sort((a, b) => a - b) }))
    .sort(
      (a, b) =>
        a.weekday - b.weekday ||
        a.firstPeriod - b.firstPeriod ||
        (a.weeks[0] ?? 0) - (b.weeks[0] ?? 0),
    );
}

export function describeSegment(segment: Segment): string {
  return `${formatTimeOfDay(segment.weekday, segment.firstPeriod, segment.lastPeriod)} · ${formatWeeks(segment.weeks)} · ${segment.room}`;
}

export function periodsIntersect(
  aFirst: number,
  aLast: number,
  bFirst: number,
  bLast: number,
): boolean {
  return Math.max(aFirst, bFirst) <= Math.min(aLast, bLast);
}

export function overlapTouches(
  overlap: Overlap,
  weekday: number,
  firstPeriod: number,
  lastPeriod: number,
  weeks: readonly number[],
): boolean {
  return (
    overlap.weekday === weekday &&
    periodsIntersect(overlap.firstPeriod, overlap.lastPeriod, firstPeriod, lastPeriod) &&
    overlap.weeks.some((week) => weeks.includes(week))
  );
}

export function isEnrolled(entry: Entry): boolean {
  return entry.section.source !== null;
}

export function remainingSeats(entry: Entry): number {
  return Math.max(entry.section.capacity - entry.section.occupied, 0);
}

export function isFull(entry: Entry): boolean {
  return entry.section.occupied >= entry.section.capacity;
}

export function formatCredits(credits: number): string {
  return Number.isInteger(credits) ? `${credits}` : `${Number(credits.toFixed(2))}`;
}

export function totalCredits(entries: readonly Entry[]): number {
  return entries.reduce((sum, entry) => sum + Number(entry.section.credits), 0);
}

/** 后端警告按语义分为跨校区通勤提醒与未完成自动校验提醒。 */
export function splitWarnings(warnings: readonly string[]): {
  campus: string[];
  unverified: string[];
} {
  const campus = warnings.filter((warning) => warning.includes('通勤'));
  const unverified = warnings.filter((warning) => !warning.includes('通勤'));
  return { campus, unverified };
}

export function resolveWeekCount(term: Term | undefined, entries: readonly Entry[]): number {
  if (term?.weekCount && term.weekCount > 0) return term.weekCount;
  let max = 0;
  for (const entry of entries) {
    for (const slot of entry.slots) max = Math.max(max, slot.week);
  }
  return max > 0 ? Math.max(max, DEFAULT_WEEK_COUNT) : DEFAULT_WEEK_COUNT;
}

/** 以学期首日推算当前教学周，学期外收敛到首周或末周。 */
export function resolveCurrentWeek(
  term: Term | undefined,
  weekCount: number,
  now = new Date(),
): number {
  if (!term?.startsOn) return 1;
  const start = new Date(`${term.startsOn.slice(0, 10)}T00:00:00`);
  if (Number.isNaN(start.getTime())) return 1;
  const days = Math.floor((now.getTime() - start.getTime()) / 86_400_000);
  const week = Math.floor(days / 7) + 1;
  return Math.min(Math.max(week, 1), weekCount);
}

function pad(value: number): string {
  return String(value).padStart(2, '0');
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  const sameYear = date.getFullYear() === new Date().getFullYear();
  const day = `${date.getMonth() + 1}月${date.getDate()}日`;
  const time = `${pad(date.getHours())}:${pad(date.getMinutes())}`;
  return sameYear ? `${day} ${time}` : `${date.getFullYear()}年${day} ${time}`;
}

export function formatClock(value: string | null | undefined): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

export function describeNoticeBefore(notice: Notice): string {
  return `${formatTimeOfDay(notice.weekday, notice.firstPeriod, notice.lastPeriod)} · ${notice.room}`;
}

export function noticeTarget(notice: Notice): {
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  room: string;
} {
  return {
    weekday: notice.newWeekday ?? notice.weekday,
    firstPeriod: notice.newFirstPeriod ?? notice.firstPeriod,
    lastPeriod: notice.newLastPeriod ?? notice.lastPeriod,
    room: notice.newRoom ?? notice.room,
  };
}

export function describeNoticeAfter(notice: Notice): string {
  if (notice.kind === 'CANCEL') return '停课';
  const target = noticeTarget(notice);
  return `${formatTimeOfDay(target.weekday, target.firstPeriod, target.lastPeriod)} · ${target.room}`;
}
