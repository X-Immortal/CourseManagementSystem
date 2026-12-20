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
  sectionId?: number;
  name: string;
  subtitle: string;
  kind: 'official' | 'candidate' | 'previous';
  candidateIndex?: number;
  parity: WeekParity;
  meeting: Meeting;
  lane: number;
  colStart: number;
  colSpan: number;
}

export interface DaySchedule {
  entries: ScheduleBlock[];
  lanes: number;
  gridCols: number;
}

function gcd(a: number, b: number): number {
  return b === 0 ? a : gcd(b, a % b);
}

function lcm(a: number, b: number): number {
  return (a / gcd(a, b)) * b;
}

export function buildScheduleDays(options: {
  official: Entry[];
  candidate?: Entry | null;
  candidates?: Entry[];
  week: number;
  parity?: WeekParity;
  notices?: Notice[];
}): DaySchedule[] {
  const { official, candidate, candidates, week, parity = 'ALL', notices } = options;
  const result: ScheduleBlock[] = [];

  function add(entry: Entry, kind: 'official' | 'candidate', candidateIndex?: number) {
    entry.meetings.forEach((meeting, index) =>
      result.push({
        id: `${kind}-${entry.section.id}-${candidateIndex ?? 0}-${index}`,
        sectionId: entry.section.id,
        name: entry.section.name,
        kind,
        candidateIndex,
        parity: weekParity(meeting.weeks),
        meeting,
        lane: 0,
        colStart: 1,
        colSpan: 1,
        subtitle:
          kind === 'candidate'
            ? candidates?.length
              ? `方案${candidateIndex! + 1} · ${entry.section.classCode}班`
              : '候选预览'
            : sourceLabel[entry.section.source!],
      }),
    );
  }

  official.forEach((entry) => add(entry, 'official'));
  if (candidates?.length) {
    candidates.forEach((entry, idx) => {
      if (!official.some((o) => o.section.id === entry.section.id)) {
        add(entry, 'candidate', idx);
      }
    });
  } else if (candidate && !official.some((entry) => entry.section.id === candidate.section.id)) {
    add(candidate, 'candidate', 0);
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
          colStart: 1,
          colSpan: 1,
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
    // 按时间重叠切分独立连通簇，避免某一时段的并排挤窄同一天其他不重叠时段的卡片。
    const clusters: { blocks: ScheduleBlock[]; laneCount: number }[] = [];
    let current: ScheduleBlock[] = [];
    let clusterEnd = -1;
    for (const b of entries) {
      if (current.length && b.meeting.firstPeriod > clusterEnd) {
        clusters.push({ blocks: current, laneCount: 1 });
        current = [];
        clusterEnd = -1;
      }
      current.push(b);
      if (b.meeting.lastPeriod > clusterEnd) clusterEnd = b.meeting.lastPeriod;
    }
    if (current.length) clusters.push({ blocks: current, laneCount: 1 });

    let maxLanes = 1;
    let gridCols = 1;
    for (const cluster of clusters) {
      const ends: number[] = [];
      for (const b of cluster.blocks) {
        const free = ends.findIndex((end) => end < b.meeting.firstPeriod);
        b.lane = free < 0 ? ends.length : free;
        ends[b.lane] = b.meeting.lastPeriod;
      }
      cluster.laneCount = Math.max(1, ends.length);
      if (cluster.laneCount > maxLanes) maxLanes = cluster.laneCount;
      gridCols = lcm(gridCols, cluster.laneCount);
    }
    for (const cluster of clusters) {
      const span = gridCols / cluster.laneCount;
      for (const b of cluster.blocks) {
        b.colSpan = span;
        b.colStart = b.lane * span + 1;
      }
    }
    return { entries, lanes: maxLanes, gridCols };
  });
}

export function nonFixedEntries(official: Entry[], candidate?: Entry | null): Entry[] {
  return [...official, ...(candidate && !candidate.section.source ? [candidate] : [])].filter(
    (e) => e.section.timeKind !== 'FIXED',
  );
}
