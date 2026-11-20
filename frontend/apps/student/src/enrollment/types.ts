/**
 * 与 backend `edu.course.enrollment.EnrollmentModels` 中的 record 一一对应。
 * Instant 序列化为 ISO 8601 字符串，BigDecimal 序列化为数字。
 */

export type TimeKind = 'FIXED' | 'FLEXIBLE' | 'UNSCHEDULED';
export type SectionStatus = 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'CANCELLED';
export type EnrollmentSource = 'SELF' | 'ASSIGNED';

export interface Section {
  id: number;
  courseId: number;
  code: string;
  name: string;
  credits: number;
  department: string;
  category: string;
  description: string;
  classCode: string;
  teacher: string;
  campus: string;
  capacity: number;
  occupied: number;
  requiredMajor: string | null;
  requiredYear: number | null;
  addDeadline: string | null;
  dropDeadline: string | null;
  opens: string;
  closes: string;
  timeKind: TimeKind;
  status: SectionStatus;
  syllabus: string;
  assessment: string;
  calendar: string;
  contentUpdatedAt: string | null;
  /** 当前学生的正式选课来源；未选为 null。 */
  source: EnrollmentSource | null;
}

/** 已叠加已发布教学变更后的逐周有效课时。停课周不出现；调课或改地点的周带 changeId。 */
export interface Slot {
  sectionId: number;
  meetingId: number;
  week: number;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  room: string;
  changeId: number | null;
}

/** 候选班与某个正式已选班在同一星期、相交节次上的碰撞，weeks 为相交周次。 */
export interface Overlap {
  sectionId: number;
  course: string;
  source: EnrollmentSource;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  weeks: number[];
}

export interface Check {
  restrictions: string[];
  warnings: string[];
  conflicts: Overlap[];
  dropRestrictions: string[];
}

export interface Entry {
  section: Section;
  slots: Slot[];
  check: Check;
}

export type NoticeKind = 'CANCEL' | 'MOVE' | 'ROOM';

export interface Notice {
  id: number;
  sectionId: number;
  name: string;
  kind: NoticeKind;
  /** 逗号分隔的受影响周次，例如 "12,13"。 */
  weeks: string;
  weekday: number;
  firstPeriod: number;
  lastPeriod: number;
  room: string;
  newWeekday: number | null;
  newFirstPeriod: number | null;
  newLastPeriod: number | null;
  newRoom: string | null;
  reason: string;
  decidedAt: string | null;
  unread: boolean;
}

export interface Workspace {
  entries: Entry[];
  notices: Notice[];
  checkedAt: string;
}

/** GET /api/terms 的学期条目，字段对应 term 表。 */
export interface Term {
  id: number;
  name: string;
  weekCount?: number;
  startsOn?: string;
  enrollmentOpens?: string;
  enrollmentCloses?: string;
}

export type EnrollmentAction = 'enroll' | 'drop';
