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
}
export interface PoolCourse {
  courseId: number;
  categoryId: number;
  code: string;
  name: string;
  catalogCredits: number;
  required: boolean;
  credits: number;
  ruleNote: string;
}
export interface Plan {
  version: Version;
  categories: Category[];
  pool: PoolCourse[];
}
export interface Options {
  versions: Version[];
  students: { id: number; username: string; displayName: string; versionId: number | null }[];
  courses: { id: number; code: string; name: string; credits: number }[];
}
export interface NewPoolCourse {
  courseId: number;
  required: boolean;
  credits: number;
  ruleNote: string;
}
export interface NewCategory {
  name: string;
  minCredits: number;
  minCourses: number;
  notes: string;
  courses: NewPoolCourse[];
  children: NewCategory[];
}
export interface NewVersion extends Omit<Version, 'id'> {
  categories: NewCategory[];
}
export interface Grade {
  score: number | null;
  gradeLabel: string | null;
  passed: boolean;
}
export type Status = 'DRAFT' | 'SUBMITTED' | 'RETURNED' | 'CONFIRMED';
export type Recognition = 'COUNTED' | 'REPEAT' | 'UNASSIGNED' | 'OTHER_VERSION' | 'FAILED';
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
  credits?: number | null;
  ruleNote?: string;
  pendingReason?: string;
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
export interface CategoryProgress extends Category {
  counts: Counts;
  poolCredits: number;
  poolCourses: number;
  courses: PoolCourse[];
  missingRequired: PoolCourse[];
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
  categoryId: number | null;
  categoryPath: string | null;
  versionCode: string | null;
  ruleNote: string | null;
  pendingReason: string | null;
  confirmedName: string;
  confirmedAt: string;
  recognition: Recognition;
}
export interface Overview {
  version: Version | null;
  counts: Counts;
  categories: CategoryProgress[];
  confirmed: Confirmed[];
  studying: {
    sectionId: number;
    code: string;
    name: string;
    classCode: string;
    credits: number;
    pendingConfirmation: boolean;
  }[];
  pendingRecognition: number;
  pendingConfirmation: number;
}
export const statusLabels: Record<Status, string> = {
  DRAFT: '已暂存',
  RETURNED: '退回修改',
  SUBMITTED: '待复核',
  CONFIRMED: '已确认',
};
export const recognitionLabels: Record<Recognition, string> = {
  COUNTED: '已计入',
  REPEAT: '重复通过 · 待认定',
  UNASSIGNED: '归属待认定',
  OTHER_VERSION: '原方案 · 待认定',
  FAILED: '未通过',
};
export function gradeText(score: number | null, label: string | null, passed: boolean | null) {
  return (
    [score == null ? '' : score + ' 分', label, passed == null ? '' : passed ? '通过' : '未通过']
      .filter(Boolean)
      .join(' · ') || '待录入'
  );
}
