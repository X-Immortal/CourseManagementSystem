import {
  days,
  sourceLabel,
  weekParity,
  type Entry,
  type Meeting,
  type Notice,
  type WeekParity,
} from './types';

export interface ScheduleBlock {
  id: string;
  name: string;
  subtitle: string;
  kind: 'official' | 'candidate' | 'previous';
  parity: WeekParity;
  meeting: Meeting;
  lane: number;
}

export interface DaySchedule {
  entries: ScheduleBlock[];
  lanes: number;
}

export function buildScheduleDays(options: {
  official: Entry[];
  candidate?: Entry | null;
  week: number;
  parity?: WeekParity;
  notices?: Notice[];
}): DaySchedule[] {
  const { official, candidate, week, parity = 'ALL', notices } = options;
  const result: ScheduleBlock[] = [];

  function add(entry: Entry, kind: 'official' | 'candidate') {
    entry.meetings.forEach((meeting, index) =>
      result.push({
        id: `${kind}-${entry.section.id}-${index}`,
        name: entry.section.name,
        kind,
        parity: weekParity(meeting.weeks),
        meeting,
        lane: 0,
        subtitle: kind === 'candidate' ? '候选预览' : sourceLabel[entry.section.source!],
      }),
    );
  }

  official.forEach((entry) => add(entry, 'official'));
  if (candidate && !official.some((entry) => entry.section.id === candidate.section.id)) {
    add(candidate, 'candidate');
  }

  if (week) {
    const latest = new Map<number, Notice>();
    const enrolledIds = new Set(official.map((entry) => entry.section.id));
    // 通知按发布顺序倒序返回，同一课时在指定周只展示最近发布的安排。
    for (const notice of notices || []) {
      if (
        enrolledIds.has(notice.sectionId) &&
        notice.weeks.includes(week) &&
        !latest.has(notice.meetingId)
      ) {
        latest.set(notice.meetingId, notice);
      }
    }
    for (const notice of latest.values()) {
      if (notice.kind !== 'ROOM') {
        result.push({
          id: `previous-${notice.id}`,
          name: notice.name,
          subtitle: notice.kind === 'CANCEL' ? '本周停课' : '原上课安排',
          kind: 'previous',
          parity: weekParity(notice.weeks),
          lane: 0,
          meeting: { ...notice, changeId: notice.id },
        });
      }
    }
  }

  function matchesParity(weeks: number[]) {
    if (parity === 'ALL') return true;
    return parity === 'ODD' ? weeks.some((w) => w % 2 === 1) : weeks.some((w) => w % 2 === 0);
  }

  return days.map((_, i) => {
    const entries = result
      .filter(
        (b) =>
          b.meeting.weekday === i + 1 &&
          (week ? b.meeting.weeks.includes(week) : matchesParity(b.meeting.weeks)),
      )
      .sort(
        (a, b) =>
          a.meeting.firstPeriod - b.meeting.firstPeriod ||
          b.meeting.lastPeriod - a.meeting.lastPeriod,
      );
    const ends: number[] = [];
    for (const b of entries) {
      const free = ends.findIndex((end) => end < b.meeting.firstPeriod);
      b.lane = free < 0 ? ends.length : free;
      ends[b.lane] = b.meeting.lastPeriod;
    }
    return { entries, lanes: Math.max(1, ends.length) };
  });
}

export function nonFixedEntries(official: Entry[], candidate?: Entry | null): Entry[] {
  return [...official, ...(candidate && !candidate.section.source ? [candidate] : [])].filter(
    (e) => e.section.timeKind !== 'FIXED',
  );
}
