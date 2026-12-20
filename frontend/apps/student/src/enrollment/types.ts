export type SectionTab = 'MAJOR' | 'PUBLIC' | 'GENERAL_REQUIRED' | 'PE' | 'YUEDU' | 'CROSS_MAJOR';
export type PublicSubTab = 'GENERAL_EDU' | 'SCIENCE_LIGHT' | 'PUBLIC_ELECTIVE';
export type GeneralRequiredSubTab = 'MATH' | 'ENGLISH' | 'POLITICS_MILITARY' | 'COMPUTER';
export type SectionSubTab = PublicSubTab | GeneralRequiredSubTab | '';
export type SortMode = 'RECOMMENDED' | 'CODE' | 'SEATS' | 'CREDITS';

export const PRIMARY_TABS: { key: SectionTab; label: string }[] = [
  { key: 'MAJOR', label: '专业' },
  { key: 'PUBLIC', label: '公共' },
  { key: 'GENERAL_REQUIRED', label: '通修' },
  { key: 'PE', label: '体育' },
  { key: 'YUEDU', label: '悦读' },
  { key: 'CROSS_MAJOR', label: '跨专业' },
];

export const SUB_TABS: Partial<Record<SectionTab, { key: SectionSubTab; label: string }[]>> = {
  PUBLIC: [
    { key: 'GENERAL_EDU', label: '导学/研讨/通识' },
    { key: 'SCIENCE_LIGHT', label: '科学之光' },
    { key: 'PUBLIC_ELECTIVE', label: '公选课' },
  ],
  GENERAL_REQUIRED: [
    { key: 'MATH', label: '大学数学' },
    { key: 'ENGLISH', label: '大学英语' },
    { key: 'POLITICS_MILITARY', label: '思政军事类' },
    { key: 'COMPUTER', label: '计算机' },
  ],
};

export const SORT_OPTIONS: { value: SortMode; label: string }[] = [
  { value: 'RECOMMENDED', label: '综合推荐' },
  { value: 'CODE', label: '按课程号' },
  { value: 'SEATS', label: '按剩余名额' },
  { value: 'CREDITS', label: '按学分' },
];

export type Source = 'SELF' | 'ASSIGNED' | 'REQUIRED';
export type TimeKind = 'FIXED' | 'FLEXIBLE' | 'UNSCHEDULED';
export interface Section {
  id: number;
  termId: number;
  courseId: number;
  code: string;
  name: string;
  credits: number;
  department: string;
  category: string;
  description: string;
  teacher: string;
  classCode: string;
  campus: string;
  capacity: number;
  occupied: number;
  requiredMajor: string | null;
  requiredYear: number | null;
  opens: string;
  closes: string;
  addDeadline: string | null;
  dropDeadline: string | null;
  timeKind: TimeKind;
  status: 'PUBLISHED' | 'CLOSED';
  source: Source | null;
  syllabus: string;
  assessment: string;
  calendar: string;
  contentUpdatedAt: string | null;
}
export interface Meeting {
  meetingId: number;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  weeks: number[];
  room: string;
  changeId: number | null;
}
export type ReasonKind =
  | 'NOT_OPEN'
  | 'WINDOW_NOT_STARTED'
  | 'WINDOW_ENDED'
  | 'ADD_DEADLINE'
  | 'DROP_DEADLINE'
  | 'MAJOR'
  | 'ENTRY_YEAR'
  | 'SAME_COURSE'
  | 'FULL'
  | 'CONFLICT'
  | 'ASSIGNED'
  | 'REQUIRED'
  | 'UNKNOWN_TIME'
  | 'PRIOR_PASSED';
export const reasonLabel: Record<ReasonKind, string> = {
  NOT_OPEN: '班级状态',
  WINDOW_NOT_STARTED: '学期窗口',
  WINDOW_ENDED: '学期窗口',
  ADD_DEADLINE: '补选期限',
  DROP_DEADLINE: '退选期限',
  MAJOR: '专业条件',
  ENTRY_YEAR: '年级条件',
  SAME_COURSE: '换班',
  FULL: '名额',
  CONFLICT: '时间冲突',
  ASSIGNED: '指选',
  REQUIRED: '必选',
  UNKNOWN_TIME: '时间待核对',
  PRIOR_PASSED: '既往已通过',
};
export interface Reason {
  kind: ReasonKind;
  message: string;
}
export interface ScheduleAlert {
  kind: 'CONFLICT' | 'CAMPUS_TRANSFER';
  sectionId: number;
  name: string;
  classCode: string;
  source: Source;
  campus: string;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  weeks: number[];
}
export interface Entry {
  section: Section;
  meetings: Meeting[];
  check: {
    addBlocks: Reason[];
    dropBlocks: Reason[];
    warnings: Reason[];
    schedule: ScheduleAlert[];
  };
  priorStudies?: { termId: number; termName: string; passed: boolean }[];
  attributions?: Attribution[];
}
export interface Attribution {
  categoryId: number;
  categoryPath: string;
  matchSource: 'POOL' | 'RULE' | 'MANUAL';
  recognizedCredits: number | null;
  countsTowardTotal: boolean;
  ruleNote: string;
  catalogCredits: number;
}
export interface FilterOptions {
  campuses: string[];
  departments: string[];
  categories: string[];
}
export interface Notice {
  id: number;
  sectionId: number;
  meetingId: number;
  name: string;
  kind: 'CANCEL' | 'MOVE' | 'ROOM';
  weeks: number[];
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  room: string;
  newWeekday: number | null;
  newFirstPeriod: number | null;
  newLastPeriod: number | null;
  newRoom: string | null;
  reason: string;
  decidedAt: string;
  unread: boolean;
}
export interface EventRow {
  id: number;
  action: 'ENROLL' | 'DROP' | 'ADMIN_CANCEL_SECTION_DROP';
  name: string;
  code: string;
  classCode: string;
  detail: string;
  occurredAt: string;
}
export interface Gap {
  id: number;
  name: string;
}
export type RecommendationGroup = 'REQUIRED_GAP' | 'SUGGESTED' | 'ELECTIVE';
export interface RecommendationItem {
  entry: Entry;
  group: RecommendationGroup;
  groupLabel: string;
  reason: string;
  matchedGapPaths: string[];
}
export interface GapShortcut {
  tab: SectionTab;
  subTab: SectionSubTab | null;
  categoryId: number | null;
  label: string;
  detail: string;
  availableCount: number;
  missingRequiredCount: number;
  remainingCredits: number;
}
export interface UnavailableGap {
  courseId: number;
  code: string;
  name: string;
  categoryPath: string;
  reason: string;
}
export interface RecommendationResponse {
  gapShortcuts: GapShortcut[];
  items: RecommendationItem[];
  unavailableGaps: UnavailableGap[];
}
export interface SearchPage {
  items: Entry[];
  total: number;
  tabCounts: Record<string, number>;
  subTabCounts: Record<string, number>;
  resolvedTab: SectionTab | null;
  resolvedSubTab: SectionSubTab | null;
}
export interface Search {
  tab: SectionTab;
  subTab: SectionSubTab;
  sort: SortMode;
  keyword: string;
  code: string;
  name: string;
  teacher: string;
  campus: string;
  department: string;
  category: string;
  categoryId: string;
  courseId: string;
  week: string;
  weekday: string;
  period: string;
  firstPeriod: string;
  lastPeriod: string;
  hideFull: boolean;
  hideConflict: boolean;
}
export const sourceLabel: Record<Source, string> = {
  SELF: '自选',
  ASSIGNED: '指选',
  REQUIRED: '必选',
};
export const timeLabel: Record<TimeKind, string> = {
  FIXED: '固定时间',
  FLEXIBLE: '自由时间',
  UNSCHEDULED: '时间待确认',
};
export const noticeLabel: Record<Notice['kind'], string> = {
  CANCEL: '停课',
  MOVE: '调课',
  ROOM: '改地点',
};
export const actionLabel: Record<EventRow['action'], string> = {
  ENROLL: '补选',
  DROP: '退选',
  ADMIN_CANCEL_SECTION_DROP: '停开撤销',
};
export const days = ['周一', '周二', '周三', '周四', '周五', '周六', '周日'];
export interface PeriodTime {
  period: number;
  start: string;
  end: string;
}
export const PERIOD_TIMES: readonly PeriodTime[] = [
  { period: 1, start: '08:00', end: '08:50' },
  { period: 2, start: '09:00', end: '09:50' },
  { period: 3, start: '10:10', end: '11:00' },
  { period: 4, start: '11:10', end: '12:00' },
  { period: 5, start: '14:00', end: '14:50' },
  { period: 6, start: '15:00', end: '15:50' },
  { period: 7, start: '16:10', end: '17:00' },
  { period: 8, start: '17:10', end: '18:00' },
  { period: 9, start: '18:30', end: '19:20' },
  { period: 10, start: '19:30', end: '20:20' },
  { period: 11, start: '20:30', end: '21:20' },
  { period: 12, start: '21:30', end: '22:20' },
];
export type WeekParity = 'ALL' | 'ODD' | 'EVEN';
export function weekParity(weeks: number[]): WeekParity {
  if (weeks.length < 2) return 'ALL';
  if (weeks.every((w) => w % 2 === 1)) return 'ODD';
  if (weeks.every((w) => w % 2 === 0)) return 'EVEN';
  return 'ALL';
}
export function weeksLabel(weeks: number[]) {
  const first = weeks[0];
  if (first === undefined) return '无上课周';
  if (weeks.length >= 3 && weeks.every((w, i) => w === first + 2 * i))
    return `${first}–${weeks[weeks.length - 1]} ${first % 2 ? '单' : '双'}周`;
  const ranges: string[] = [];
  let start = weeks[0];
  weeks.forEach((week, i) => {
    if (week + 1 === weeks[i + 1]) return;
    ranges.push(start === week ? String(week) : `${start}–${week}`);
    start = weeks[i + 1];
  });
  return `第 ${ranges.join('、')} 周`;
}
export function timeLabelOf(day: number, first: number, last: number) {
  return `${days[day - 1]} 第 ${first === last ? first : first + '–' + last} 节`;
}
export function scheduleOf(e: Entry) {
  return (
    e.meetings
      .map(
        (m) =>
          `${timeLabelOf(m.weekday, m.firstPeriod, m.lastPeriod)} · ${weeksLabel(m.weeks)} · ${m.room}`,
      )
      .join('；') ||
    (e.section.timeKind === 'FIXED' ? '本学期无有效课时' : timeLabel[e.section.timeKind])
  );
}
export function stamp(value: string | null) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '待发布';
}
