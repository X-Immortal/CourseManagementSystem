import { describe, expect, it } from 'vitest';
import { scheduleOf, timeLabelOf, weekParity, weeksLabel, type Entry } from './types';

function makeEntry(timeKind: Entry['section']['timeKind'], meetings: Entry['meetings']): Entry {
  return {
    section: {
      id: 1,
      termId: 2,
      courseId: 10,
      code: 'CS101',
      name: '编译原理',
      credits: 4,
      department: '计算机学院',
      category: '专业核心',
      description: '',
      teacher: '王老师',
      classCode: '01',
      campus: '主校区',
      capacity: 60,
      occupied: 40,
      requiredMajor: null,
      requiredYear: null,
      opens: '2026-09-01T00:00:00Z',
      closes: '2026-09-20T00:00:00Z',
      addDeadline: null,
      dropDeadline: null,
      timeKind,
      status: 'PUBLISHED',
      source: null,
      syllabus: '',
      assessment: '',
      calendar: '',
      contentUpdatedAt: null,
    },
    meetings,
    check: { addBlocks: [], dropBlocks: [], warnings: [], schedule: [] },
  };
}

describe('enrollment types helpers', () => {
  it('formats weeksLabel for empty, odd/even, continuous, and discrete weeks', () => {
    expect(weeksLabel([])).toBe('无上课周');
    expect(weeksLabel([1, 3, 5, 7])).toBe('1–7 单周');
    expect(weeksLabel([2, 4, 6])).toBe('2–6 双周');
    expect(weeksLabel([1, 3])).toBe('第 1、3 周');
    expect(weeksLabel([1, 2, 3, 4])).toBe('第 1–4 周');
    expect(weeksLabel([1, 2, 3, 5, 7, 8])).toBe('第 1–3、5、7–8 周');
    expect(weekParity([1, 3, 5, 9])).toBe('ODD');
    expect(weekParity([2, 4, 6, 8])).toBe('EVEN');
    expect(weekParity([1, 2, 3, 4])).toBe('ALL');
    expect(weekParity([1])).toBe('ALL');
  });

  it('formats timeLabelOf for single period and period ranges', () => {
    expect(timeLabelOf(1, 3, 3)).toBe('周一 第 3 节');
    expect(timeLabelOf(5, 1, 2)).toBe('周五 第 1–2 节');
  });

  it('formats scheduleOf for scheduled meetings and empty meeting fallbacks', () => {
    const scheduled = makeEntry('FIXED', [
      {
        meetingId: 1,
        weekday: 1,
        firstPeriod: 1,
        lastPeriod: 2,
        weeks: [1, 2, 3, 4],
        room: 'A101',
        changeId: null,
      },
      {
        meetingId: 2,
        weekday: 3,
        firstPeriod: 5,
        lastPeriod: 5,
        weeks: [2, 4, 6],
        room: 'B202',
        changeId: null,
      },
    ]);
    expect(scheduleOf(scheduled)).toBe(
      '周一 第 1–2 节 · 第 1–4 周 · A101；周三 第 5 节 · 2–6 双周 · B202',
    );
    expect(scheduleOf(makeEntry('FIXED', []))).toBe('本学期无有效课时');
    expect(scheduleOf(makeEntry('FLEXIBLE', []))).toBe('自由时间');
    expect(scheduleOf(makeEntry('UNSCHEDULED', []))).toBe('时间待确认');
  });
});
