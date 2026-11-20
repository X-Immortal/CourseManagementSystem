import {
  SOURCE_LABEL,
  formatTimeOfDay,
  formatWeeks,
  groupSlots,
  isEnrolled,
  noticeTarget,
  overlapTouches,
  parseWeeks,
} from './schedule';
import type { Entry, Notice } from './types';

/** 课表格子的视觉语义；颜色之外均附文字标识。 */
export type BlockTone = 'self' | 'assigned' | 'preview' | 'cancelled' | 'moved-out';

export interface GridBlock {
  key: string;
  sectionId: number;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  tone: BlockTone;
  title: string;
  meta: string[];
  badges: string[];
  conflict: boolean;
  focused: boolean;
}

export interface OverlayOptions {
  enrolled: readonly Entry[];
  candidate?: Entry | null;
  focusedSectionId?: number | null;
}

function enrolledTone(entry: Entry): BlockTone {
  return entry.section.source === 'ASSIGNED' ? 'assigned' : 'self';
}

function sourceBadge(entry: Entry): string {
  return entry.section.source ? SOURCE_LABEL[entry.section.source] : '';
}

function previewCandidate(options: OverlayOptions): Entry | null {
  const candidate = options.candidate ?? null;
  return candidate && !isEnrolled(candidate) ? candidate : null;
}

/** 学期整体视图：按上课片段聚合周次，候选班以虚线叠加，碰撞片段按后端冲突结果标红。 */
export function buildSemesterBlocks(options: OverlayOptions): GridBlock[] {
  const candidate = previewCandidate(options);
  const conflicts = candidate?.check.conflicts ?? [];
  const blocks: GridBlock[] = [];

  for (const entry of options.enrolled) {
    if (entry.section.timeKind !== 'FIXED') continue;
    for (const segment of groupSlots(entry.slots)) {
      const conflict = conflicts.some(
        (overlap) =>
          overlap.sectionId === entry.section.id &&
          overlapTouches(
            overlap,
            segment.weekday,
            segment.firstPeriod,
            segment.lastPeriod,
            segment.weeks,
          ),
      );
      blocks.push({
        key: `e-${segment.key}`,
        sectionId: entry.section.id,
        weekday: segment.weekday,
        firstPeriod: segment.firstPeriod,
        lastPeriod: segment.lastPeriod,
        tone: enrolledTone(entry),
        title: entry.section.name,
        meta: [formatWeeks(segment.weeks), segment.room],
        badges: [sourceBadge(entry), segment.changeId !== null ? '已变更' : ''].filter(Boolean),
        conflict,
        focused: options.focusedSectionId === entry.section.id,
      });
    }
  }

  if (candidate && candidate.section.timeKind === 'FIXED') {
    for (const segment of groupSlots(candidate.slots)) {
      const hits = conflicts.filter((overlap) =>
        overlapTouches(
          overlap,
          segment.weekday,
          segment.firstPeriod,
          segment.lastPeriod,
          segment.weeks,
        ),
      );
      blocks.push({
        key: `p-${segment.key}`,
        sectionId: candidate.section.id,
        weekday: segment.weekday,
        firstPeriod: segment.firstPeriod,
        lastPeriod: segment.lastPeriod,
        tone: 'preview',
        title: candidate.section.name,
        meta: [
          formatWeeks(segment.weeks),
          segment.room,
          ...hits.map((overlap) => `与《${overlap.course}》冲突 ${formatWeeks(overlap.weeks)}`),
        ],
        badges: ['预览中', hits.length > 0 ? '确定冲突' : ''].filter(Boolean),
        conflict: hits.length > 0,
        focused: true,
      });
    }
  }

  return blocks;
}

/** 指定教学周视图：使用逐周有效课时，叠加已发布停调课的原位置与调入标识。 */
export function buildWeekBlocks(
  options: OverlayOptions & { week: number; notices?: readonly Notice[] },
): GridBlock[] {
  const { week } = options;
  const candidate = previewCandidate(options);
  const conflicts = (candidate?.check.conflicts ?? []).filter((overlap) =>
    overlap.weeks.includes(week),
  );
  const noticeById = new Map((options.notices ?? []).map((notice) => [notice.id, notice]));
  const enrolledIds = new Set(options.enrolled.map((entry) => entry.section.id));
  const blocks: GridBlock[] = [];

  for (const entry of options.enrolled) {
    for (const slot of entry.slots) {
      if (slot.week !== week) continue;
      const notice = slot.changeId !== null ? noticeById.get(slot.changeId) : undefined;
      const badges = [sourceBadge(entry)];
      const meta = [slot.room];
      if (notice?.kind === 'MOVE') {
        badges.push('调入');
        meta.push(`原 ${formatTimeOfDay(notice.weekday, notice.firstPeriod, notice.lastPeriod)}`);
      } else if (notice?.kind === 'ROOM') {
        badges.push('改地点');
        meta.push(`原 ${notice.room}`);
      } else if (slot.changeId !== null) {
        badges.push('已变更');
      }
      blocks.push({
        key: `e-${slot.sectionId}-${slot.meetingId}-${slot.week}-${slot.weekday}-${slot.firstPeriod}`,
        sectionId: entry.section.id,
        weekday: slot.weekday,
        firstPeriod: slot.firstPeriod,
        lastPeriod: slot.lastPeriod,
        tone: enrolledTone(entry),
        title: entry.section.name,
        meta,
        badges: badges.filter(Boolean),
        conflict: conflicts.some(
          (overlap) =>
            overlap.sectionId === entry.section.id &&
            overlapTouches(overlap, slot.weekday, slot.firstPeriod, slot.lastPeriod, [week]),
        ),
        focused: options.focusedSectionId === entry.section.id,
      });
    }
  }

  for (const notice of options.notices ?? []) {
    if (!enrolledIds.has(notice.sectionId) || notice.kind === 'ROOM') continue;
    if (!parseWeeks(notice.weeks).includes(week)) continue;
    const target = noticeTarget(notice);
    blocks.push({
      key: `n-${notice.id}-${week}`,
      sectionId: notice.sectionId,
      weekday: notice.weekday,
      firstPeriod: notice.firstPeriod,
      lastPeriod: notice.lastPeriod,
      tone: notice.kind === 'CANCEL' ? 'cancelled' : 'moved-out',
      title: notice.name,
      meta:
        notice.kind === 'CANCEL'
          ? [notice.reason]
          : [`调至 ${formatTimeOfDay(target.weekday, target.firstPeriod, target.lastPeriod)}`],
      badges: [notice.kind === 'CANCEL' ? '停课' : '已调出'],
      conflict: false,
      focused: false,
    });
  }

  if (candidate && candidate.section.timeKind === 'FIXED') {
    for (const slot of candidate.slots) {
      if (slot.week !== week) continue;
      const hits = conflicts.filter((overlap) =>
        overlapTouches(overlap, slot.weekday, slot.firstPeriod, slot.lastPeriod, [week]),
      );
      blocks.push({
        key: `p-${slot.sectionId}-${slot.meetingId}-${slot.week}-${slot.weekday}-${slot.firstPeriod}`,
        sectionId: candidate.section.id,
        weekday: slot.weekday,
        firstPeriod: slot.firstPeriod,
        lastPeriod: slot.lastPeriod,
        tone: 'preview',
        title: candidate.section.name,
        meta: [slot.room, ...hits.map((overlap) => `与《${overlap.course}》冲突`)],
        badges: ['预览中', hits.length > 0 ? '确定冲突' : ''].filter(Boolean),
        conflict: hits.length > 0,
        focused: true,
      });
    }
  }

  return blocks;
}
