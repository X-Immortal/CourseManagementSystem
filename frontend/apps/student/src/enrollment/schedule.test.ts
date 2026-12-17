import { describe, expect, it } from 'vitest';
import { buildScheduleDays, nonFixedEntries } from './schedule';
import type { Entry, Notice, Section } from './types';

function makeSection(overrides: Partial<Section> = {}): Section {
  return {
    id: 1,
    termId: 2,
    courseId: 10,
    code: 'CS101',
    name: '程序设计基础',
    credits: 3,
    department: '计算机学院',
    category: '专业基础',
    description: '',
    teacher: '张老师',
    classCode: '01',
    campus: '主校区',
    capacity: 60,
    occupied: 30,
    requiredMajor: null,
    requiredYear: null,
    opens: '2026-09-01T00:00:00Z',
    closes: '2026-09-20T00:00:00Z',
    addDeadline: null,
    dropDeadline: null,
    timeKind: 'FIXED',
    status: 'PUBLISHED',
    source: 'SELF',
    syllabus: '',
    assessment: '',
    calendar: '',
    contentUpdatedAt: null,
    ...overrides,
  };
}

function makeEntry(sectionOverrides: Partial<Section>, meetings: Entry['meetings']): Entry {
  return {
    section: makeSection(sectionOverrides),
    meetings,
    check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
  };
}

function makeNotice(overrides: Partial<Notice> = {}): Notice {
  return {
    id: 100,
    sectionId: 1,
    meetingId: 11,
    name: '程序设计基础',
    kind: 'CANCEL',
    weeks: [3],
    weekday: 1,
    firstPeriod: 1,
    lastPeriod: 2,
    room: 'A101',
    newWeekday: null,
    newFirstPeriod: null,
    newLastPeriod: null,
    newRoom: null,
    reason: '节假日',
    decidedAt: '2026-09-10T08:00:00Z',
    unread: true,
    ...overrides,
  };
}

describe('buildScheduleDays', () => {
  it('expands whole semester vs specific week and deduplicates candidate matching official', () => {
    const official = [
      makeEntry({ id: 1, name: '程序设计基础', source: 'SELF' }, [
        {
          meetingId: 11,
          weekday: 1,
          firstPeriod: 1,
          lastPeriod: 2,
          weeks: [1, 2],
          room: 'A101',
          changeId: null,
        },
        {
          meetingId: 12,
          weekday: 3,
          firstPeriod: 3,
          lastPeriod: 4,
          weeks: [3, 4],
          room: 'A102',
          changeId: null,
        },
      ]),
    ];
    const duplicateCandidate = makeEntry({ id: 1, name: '程序设计基础', source: 'SELF' }, [
      {
        meetingId: 11,
        weekday: 1,
        firstPeriod: 1,
        lastPeriod: 2,
        weeks: [1, 2],
        room: 'A101',
        changeId: null,
      },
    ]);
    const whole = buildScheduleDays({ official, candidate: duplicateCandidate, week: 0 });
    expect(whole[0]!.entries).toHaveLength(1);
    expect(whole[2]!.entries).toHaveLength(1);
    expect(whole[0]!.entries[0]!.kind).toBe('official');

    const freshCandidate = makeEntry({ id: 2, name: '人机交互系统', source: null }, [
      {
        meetingId: 21,
        weekday: 1,
        firstPeriod: 5,
        lastPeriod: 6,
        weeks: [3],
        room: 'B201',
        changeId: null,
      },
    ]);
    const weekThree = buildScheduleDays({ official, candidate: freshCandidate, week: 3 });
    expect(weekThree[0]!.entries.map((b) => [b.name, b.kind, b.subtitle])).toEqual([
      ['人机交互系统', 'candidate', '候选预览'],
    ]);
    expect(weekThree[2]!.entries.map((b) => b.name)).toEqual(['程序设计基础']);
  });

  it('merges latest notice per meetingId, handles CANCEL/MOVE/ROOM, and ignores non-enrolled notices', () => {
    const official = [
      makeEntry({ id: 1, name: '程序设计基础', source: 'REQUIRED' }, [
        {
          meetingId: 11,
          weekday: 2,
          firstPeriod: 3,
          lastPeriod: 4,
          weeks: [3],
          room: '新楼302',
          changeId: 202,
        },
        {
          meetingId: 12,
          weekday: 4,
          firstPeriod: 1,
          lastPeriod: 2,
          weeks: [3],
          room: 'C101',
          changeId: 203,
        },
      ]),
    ];
    const notices: Notice[] = [
      // Latest notice for meeting 11 is MOVE (desc publish order)
      makeNotice({
        id: 202,
        sectionId: 1,
        meetingId: 11,
        kind: 'MOVE',
        weeks: [3],
        weekday: 1,
        firstPeriod: 1,
        lastPeriod: 2,
        room: '旧楼101',
        newWeekday: 2,
        newFirstPeriod: 3,
        newLastPeriod: 4,
        newRoom: '新楼302',
      }),
      // Older notice for meeting 11 should be ignored after id 202
      makeNotice({
        id: 201,
        sectionId: 1,
        meetingId: 11,
        kind: 'CANCEL',
        weeks: [3],
        weekday: 1,
        firstPeriod: 1,
        lastPeriod: 2,
        room: '旧楼101',
      }),
      // ROOM notice should not create a previous block
      makeNotice({
        id: 203,
        sectionId: 1,
        meetingId: 12,
        kind: 'ROOM',
        weeks: [3],
        weekday: 4,
        firstPeriod: 1,
        lastPeriod: 2,
        room: 'C100',
        newRoom: 'C101',
      }),
      // CANCEL notice for a separate meeting (not in official.meetings for week 3)
      makeNotice({
        id: 204,
        sectionId: 1,
        meetingId: 13,
        kind: 'CANCEL',
        weeks: [3],
        weekday: 5,
        firstPeriod: 5,
        lastPeriod: 6,
        room: 'D201',
      }),
      // Non-enrolled section notice must be ignored
      makeNotice({
        id: 205,
        sectionId: 999,
        meetingId: 99,
        name: '未选课程',
        kind: 'CANCEL',
        weeks: [3],
        weekday: 5,
        firstPeriod: 1,
        lastPeriod: 2,
        room: 'E101',
      }),
    ];

    const days = buildScheduleDays({ official, week: 3, notices });
    expect(days[0]!.entries).toHaveLength(1);
    expect(days[0]!.entries[0]).toMatchObject({
      kind: 'previous',
      subtitle: '原上课安排',
      meeting: { room: '旧楼101', changeId: 202 },
    });
    expect(days[3]!.entries).toHaveLength(1);
    expect(days[3]!.entries[0]!.kind).toBe('official');
    expect(days[4]!.entries).toHaveLength(1);
    expect(days[4]!.entries[0]).toMatchObject({
      kind: 'previous',
      subtitle: '本周停课',
      meeting: { room: 'D201', changeId: 204 },
    });
  });

  it('assigns lanes cleanly for overlapping and sequential blocks', () => {
    const official = [
      makeEntry({ id: 1, name: '课程A', source: 'SELF' }, [
        {
          meetingId: 1,
          weekday: 1,
          firstPeriod: 1,
          lastPeriod: 3,
          weeks: [1],
          room: '101',
          changeId: null,
        },
        {
          meetingId: 2,
          weekday: 1,
          firstPeriod: 4,
          lastPeriod: 5,
          weeks: [1],
          room: '102',
          changeId: null,
        },
      ]),
      makeEntry({ id: 2, name: '课程B', source: 'ASSIGNED' }, [
        {
          meetingId: 3,
          weekday: 1,
          firstPeriod: 1,
          lastPeriod: 2,
          weeks: [1],
          room: '201',
          changeId: null,
        },
      ]),
    ];
    const monday = buildScheduleDays({ official, week: 1 })[0]!;
    expect(monday.lanes).toBe(2);
    expect(monday.entries.map((b) => [b.name, b.lane])).toEqual([
      ['课程A', 0],
      ['课程B', 1],
      ['课程A', 0],
    ]);
  });

  it('gives non-overlapping periods full column span even when another period has 3 overlapping blocks', () => {
    const official = [
      makeEntry({ id: 1, name: '单课5-6', source: 'SELF' }, [
        {
          meetingId: 1,
          weekday: 1,
          firstPeriod: 5,
          lastPeriod: 6,
          weeks: [1],
          room: 'A',
          changeId: null,
        },
      ]),
      makeEntry({ id: 2, name: '并排7-8甲', source: 'SELF' }, [
        {
          meetingId: 2,
          weekday: 1,
          firstPeriod: 7,
          lastPeriod: 8,
          weeks: [1],
          room: 'B',
          changeId: null,
        },
      ]),
      makeEntry({ id: 3, name: '并排7-8乙', source: 'SELF' }, [
        {
          meetingId: 3,
          weekday: 1,
          firstPeriod: 7,
          lastPeriod: 8,
          weeks: [1],
          room: 'C',
          changeId: null,
        },
      ]),
      makeEntry({ id: 4, name: '并排7-8丙', source: 'SELF' }, [
        {
          meetingId: 4,
          weekday: 1,
          firstPeriod: 7,
          lastPeriod: 8,
          weeks: [1],
          room: 'D',
          changeId: null,
        },
      ]),
    ];
    const monday = buildScheduleDays({ official, week: 1 })[0]!;
    expect(monday.lanes).toBe(3);
    expect(monday.gridCols).toBe(3);
    expect(monday.entries.map((b) => [b.name, b.colStart, b.colSpan])).toEqual([
      ['单课5-6', 1, 3],
      ['并排7-8甲', 1, 1],
      ['并排7-8乙', 2, 1],
      ['并排7-8丙', 3, 1],
    ]);
  });
});

describe('nonFixedEntries', () => {
  it('filters out FIXED entries and deduplicates enrolled candidate', () => {
    const fixed = makeEntry({ id: 1, timeKind: 'FIXED', source: 'SELF' }, []);
    const flex = makeEntry({ id: 2, timeKind: 'FLEXIBLE', source: 'ASSIGNED' }, []);
    const candidateUnscheduled = makeEntry({ id: 3, timeKind: 'UNSCHEDULED', source: null }, []);
    const candidateEnrolled = makeEntry({ id: 4, timeKind: 'FLEXIBLE', source: 'SELF' }, []);

    expect(nonFixedEntries([fixed, flex], candidateUnscheduled).map((e) => e.section.id)).toEqual([
      2, 3,
    ]);
    expect(nonFixedEntries([fixed, flex], candidateEnrolled).map((e) => e.section.id)).toEqual([2]);
  });
});
