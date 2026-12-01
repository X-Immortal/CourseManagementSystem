import { describe, expect, it } from 'vitest';
import { meetingText, weekText, weekday } from './catalog';

describe('teaching catalog formatters', () => {
  it('maps weekday numbers 1-7 to Chinese weekday labels', () => {
    expect([1, 2, 3, 4, 5, 6, 7].map(weekday)).toEqual([
      '周一',
      '周二',
      '周三',
      '周四',
      '周五',
      '周六',
      '周日',
    ]);
  });

  it('compacts contiguous and discrete week lists into readable ranges', () => {
    expect(weekText([])).toBe('');
    expect(weekText([4])).toBe('4');
    expect(weekText([1, 2, 3, 5, 7, 8, 9])).toBe('1–3、5、7–9');
  });

  it('formats a meeting into weekday, period range, room, and weeks', () => {
    expect(
      meetingText({
        weekday: 2,
        firstPeriod: 3,
        lastPeriod: 4,
        weeks: [1, 2, 3, 4, 6],
        room: '教一 204',
      }),
    ).toBe('周二 第3–4节 · 教一 204 · 第1–4、6周');
  });
});
