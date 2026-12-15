export type ChoiceMode = 'ALL' | 'CHOOSE_K';
export type RequirementLevel = 'GRADUATION' | 'ADVISORY';
export type ContributionStatus =
  'COUNTED' | 'REPEAT' | 'CAP_REACHED' | 'CONDITION_ONLY' | 'UNMATCHED_RULE' | 'FAILED';
export type NodeStatus = 'SATISFIED' | 'IN_PROGRESS' | 'ALTERNATIVE_NOT_NEEDED';
export type OfferingStatus = 'OFFERED_CURRENT_TERM' | 'OFFERED_HISTORICALLY' | 'NO_OFFERING_DATA';

export interface Version {
  id: number;
  code: string;
  name: string;
  major: string;
  entryYear: number;
  studyType: string;
  minCredits: number;
  notes: string;
}
export interface Category {
  id: number;
  parentId: number | null;
  name: string;
  path: string;
  depth: number;
  minCredits: number;
  minCourses: number;
  notes: string;
  choiceMode: ChoiceMode;
  minSubgroups: number;
  requirementLevel: RequirementLevel;
}
export interface PoolCourse {
  courseId: number;
  categoryId: number;
  code: string;
  name: string;
  catalogCredits: number;
  required: boolean;
  creditOverride: number | null;
  countsTowardTotal: boolean;
  ruleNote: string;
}
export interface MatchRule {
  id: number;
  versionId: number;
  categoryId: number;
  courseGroupId: number | null;
  department: string | null;
  courseCategory: string | null;
  excludeDepartment: string | null;
  creditOverride: number | null;
  maxCourses: number | null;
  maxCredits: number | null;
  countsTowardTotal: boolean;
  ruleNote: string;
}
export interface GroupCourse {
  courseId: number;
  code: string;
  name: string;
  credits: number;
}
export interface CourseGroup {
  id: number;
  code: string;
  name: string;
  description: string;
  members: GroupCourse[];
}
export interface Plan {
  version: Version;
  categories: Category[];
  pool: PoolCourse[];
  rules: MatchRule[];
  groups: CourseGroup[];
}
export interface Options {
  versions: Version[];
  students: { id: number; username: string; displayName: string; versionId: number | null }[];
  courses: { id: number; code: string; name: string; credits: number }[];
  categories: { id: number; versionId: number; name: string; path: string }[];
}
export interface NewPoolCourse {
  courseId: number;
  required: boolean;
  creditOverride?: number | null;
  countsTowardTotal?: boolean;
  ruleNote: string;
}
export interface NewRule {
  courseGroupId?: number | null;
  department?: string | null;
  courseCategory?: string | null;
  excludeDepartment?: string | null;
  creditOverride?: number | null;
  maxCourses?: number | null;
  maxCredits?: number | null;
  countsTowardTotal?: boolean | null;
  ruleNote?: string | null;
}
export interface NewCategory {
  name: string;
  minCredits: number;
  minCourses: number;
  notes: string;
  choiceMode?: ChoiceMode | null;
  minSubgroups?: number | null;
  requirementLevel?: RequirementLevel | null;
  courses: NewPoolCourse[];
  rules: NewRule[];
  children: NewCategory[];
}
export interface NewVersion extends Omit<Version, 'id'> {
  categories: NewCategory[];
}
export interface NewCourseGroup {
  code: string;
  name: string;
  description: string;
  courseIds: number[];
}
export interface Grade {
  score: number | null;
  gradeLabel: string | null;
  passed: boolean;
}
export type Status = 'DRAFT' | 'SUBMITTED' | 'RETURNED' | 'CONFIRMED';
export interface Section {
  id: number;
  code: string;
  name: string;
  classCode: string;
}
export interface Roster {
  studentId: number;
  username: string;
  studentName: string;
  resultId: number | null;
  status: Status | null;
  score: number | null;
  gradeLabel: string | null;
  passed: boolean | null;
  reviewNote: string | null;
}
export interface Entry extends Grade {
  id: number;
  studentId: number;
  studentName: string;
  courseId: number;
  courseCode: string;
  courseName: string;
  sectionId: number | null;
  classCode: string | null;
  status: Status;
  reviewNote: string;
  versionCode: string | null;
  categoryPath: string | null;
  recognizedCredits: number | null;
  ruleNote: string | null;
  pendingReason: string | null;
  confirmedName: string | null;
  confirmedAt: string | null;
}
export interface Decision {
  manualCategoryId?: number | null;
  manualCredits?: number | null;
  manualRuleNote?: string | null;
  pendingReason?: string | null;
}
export interface Change {
  id: number;
  beforeScore: number | null;
  beforeGrade: string | null;
  beforePassed: boolean;
  afterScore: number | null;
  afterGrade: string | null;
  afterPassed: boolean;
  beforeCredits: number | null;
  beforeVersion: string | null;
  beforeCategory: string | null;
  beforeRule: string | null;
  beforePending: string | null;
  afterCredits: number | null;
  afterVersion: string | null;
  afterCategory: string | null;
  afterRule: string | null;
  afterPending: string | null;
  correctedName: string;
  correctedAt: string;
  reason: string;
}
export interface Counts {
  completedCredits: number;
  completedCourses: number;
  studyingCredits: number;
  studyingCourses: number;
  remainingCredits: number;
  remainingCourses: number;
}
export interface CourseLine {
  courseId: number;
  code: string;
  name: string;
  required: boolean;
  catalogCredits: number;
  recognizedCredits: number | null;
  status: 'PASSED' | 'STUDYING' | 'NOT_TAKEN' | 'CAP_REACHED';
  ruleNote: string;
  offeringStatus: OfferingStatus;
  offeringTermName: string | null;
  currentSections: number | null;
  sectionId: number | null;
  classCode: string | null;
  source: string | null;
}
export interface CategoryProgress extends Category {
  poolCredits: number;
  poolCourses: number;
  counts: Counts;
  courses: CourseLine[];
  missingRequired: CourseLine[];
  studyingRequired: CourseLine[];
  actionableMissing: CourseLine[];
  status: NodeStatus;
  satisfiedBy: string | null;
}
export interface MatchedCategory {
  categoryId: number;
  categoryPath: string;
  matchSource: 'POOL' | 'RULE' | 'MANUAL';
  recognizedCredits: number | null;
  countsTowardTotal: boolean;
  capped: boolean;
  ruleNote: string;
}
export interface Snapshot {
  id: number;
  versionId: number | null;
  versionCode: string | null;
  categoryId: number | null;
  categoryPath: string | null;
  matchSource: 'POOL' | 'RULE' | 'MANUAL' | 'UNMATCHED';
  recognizedCredits: number | null;
  countsTowardTotal: boolean;
  ruleNote: string;
}
export interface Confirmed extends Grade {
  id: number;
  courseId: number;
  courseCode: string;
  courseName: string;
  termName: string;
  classCode: string | null;
  catalogCredits: number;
  recognizedCredits: number | null;
  totalCreditContribution: number;
  contributionStatus: ContributionStatus;
  matchedCategories: MatchedCategory[];
  snapshots: Snapshot[];
  versionCode: string | null;
  categoryId: number | null;
  categoryPath: string | null;
  ruleNote: string | null;
  pendingReason: string | null;
  confirmedName: string;
  confirmedAt: string;
}
export interface Studying {
  sectionId: number;
  courseId: number;
  code: string;
  name: string;
  classCode: string;
  credits: number;
  pendingConfirmation: boolean;
  source: string;
}
export interface Overview {
  version: Version | null;
  counts: Counts;
  categories: CategoryProgress[];
  confirmed: Confirmed[];
  studying: Studying[];
  pendingRecognition: number;
  pendingConfirmation: number;
}
export const statusLabels: Record<Status, string> = {
  DRAFT: '已暂存',
  RETURNED: '退回修改',
  SUBMITTED: '待复核',
  CONFIRMED: '已确认',
};
export const contributionStatusLabels: Record<ContributionStatus, string> = {
  COUNTED: '有效计入',
  REPEAT: '重复通过 · 不计学分',
  CAP_REACHED: '超出上限 · 不计学分',
  CONDITION_ONLY: '仅满足条件 · 不额外加分',
  UNMATCHED_RULE: '暂无对应规则',
  FAILED: '未通过',
};
export const nodeStatusLabels: Record<NodeStatus, string> = {
  SATISFIED: '已达标',
  IN_PROGRESS: '进行中',
  ALTERNATIVE_NOT_NEEDED: '已由其他路径满足',
};
export const offeringLabels: Record<OfferingStatus, string> = {
  OFFERED_CURRENT_TERM: '本学期有班',
  OFFERED_HISTORICALLY: '仅历史学期开过',
  NO_OFFERING_DATA: '暂无开课数据',
};
export function gradeText(score: number | null, label: string | null, passed: boolean | null) {
  return (
    [score == null ? '' : score + ' 分', label, passed == null ? '' : passed ? '通过' : '未通过']
      .filter(Boolean)
      .join(' · ') || '待录入'
  );
}
