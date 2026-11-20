export interface TermOption {
  id: number;
  name: string;
}

export interface ProgramOption {
  id: number;
  code: string;
  name: string;
  major: string;
  entryYear: number;
  studyType: string;
  totalCredits: number;
  description: string;
  isBound: boolean;
}

export interface StudentInfo {
  id: number;
  username: string;
  displayName: string;
  major: string;
  entryYear: number | null;
}

export interface ProgressSummary {
  requiredTotalCredits: number;
  completedCredits: number;
  completedCourses: number;
  inProgressCredits: number;
  inProgressCourses: number;
  remainingCredits: number;
  pendingRecognitionCredits: number;
  pendingRecognitionCourses: number;
  failedCourses: number;
  pendingConfirmationCourses: number;
}

export interface MissingRequiredCourse {
  courseId: number;
  courseCode: string;
  courseName: string;
  catalogCredits: number;
}

export interface CategoryCourseItem {
  courseId: number;
  courseCode: string;
  courseName: string;
  catalogCredits: number;
  recognizedCredits: number | null;
  recognitionRule: string;
  isRequired: boolean;
  studentStatus: string;
}

export interface CategoryProgressNode {
  id: number;
  parentId: number | null;
  name: string;
  fullPath: string;
  minCredits: number;
  minCourses: number;
  notes: string;
  completedCredits: number;
  completedCourses: number;
  inProgressCredits: number;
  inProgressCourses: number;
  remainingCredits: number;
  remainingCourses: number;
  poolCredits: number;
  poolCourses: number;
  missingRequiredCourses: MissingRequiredCourse[];
  courses: CategoryCourseItem[];
  children: CategoryProgressNode[];
}

export interface StudentResultItem {
  resultId: number;
  termId: number;
  termName: string;
  courseId: number;
  courseCode: string;
  courseName: string;
  sectionId: number | null;
  classCode: string;
  teacherName: string;
  score: number | null;
  gradeLabel: string;
  passed: boolean;
  catalogCredits: number;
  recognizedCredits: number | null;
  creditDifference: boolean;
  categoryId: number | null;
  categoryPath: string;
  recognitionStatus: string;
  recognitionRule: string;
  pendingReason: string;
  confirmedByName: string;
  confirmedAt: string | null;
  correctionCount: number;
}

export interface StudentInProgressItem {
  enrollmentId: number;
  sectionId: number;
  termId: number;
  termName: string;
  courseId: number;
  courseCode: string;
  courseName: string;
  catalogCredits: number;
  classCode: string;
  campus: string;
  teacherName: string;
  enrollmentSource: string;
  resultStatus: string;
  categoryPath: string;
}

export interface StudentProgressOverview {
  student: StudentInfo;
  program: ProgramOption;
  availablePrograms: ProgramOption[];
  summary: ProgressSummary;
  categories: CategoryProgressNode[];
  completedRecords: StudentResultItem[];
  inProgressRecords: StudentInProgressItem[];
  failedRecords: StudentResultItem[];
  pendingRecognitionRecords: StudentResultItem[];
}

export interface CorrectionLogItem {
  id: number;
  resultId: number;
  prevScore: number;
  newScore: number;
  prevPassed: boolean | null;
  newPassed: boolean | null;
  prevRecognizedCredits: number;
  newRecognizedCredits: number;
  prevCategoryId: number | null;
  prevCategoryPath: string;
  newCategoryId: number | null;
  newCategoryPath: string;
  prevRecognitionStatus: string;
  newRecognitionStatus: string;
  prevRecognitionRule: string;
  newRecognitionRule: string;
  reason: string;
  correctedBy: number;
  correctedByName: string;
  correctedAt: string | null;
}

export interface ResultTraceDetail {
  record: StudentResultItem;
  corrections: CorrectionLogItem[];
}

export interface TeacherSectionSummary {
  sectionId: number;
  termId: number;
  termName: string;
  courseId: number;
  courseCode: string;
  courseName: string;
  catalogCredits: number;
  classCode: string;
  campus: string;
  sectionStatus: string;
  enrolledCount: number;
  draftCount: number;
  submittedCount: number;
  confirmedCount: number;
  returnedCount: number;
}

export interface TeacherSectionListResponse {
  terms: TermOption[];
  sections: TeacherSectionSummary[];
}

export interface TeacherRosterItem {
  studentId: number;
  studentUsername: string;
  studentName: string;
  major: string;
  entryYear: number | null;
  enrollmentSource: string;
  resultId: number | null;
  score: number | null;
  gradeLabel: string;
  passed: boolean | null;
  status: string;
  teacherNote: string;
  reviewNote: string;
  submittedAt: string | null;
  confirmedAt: string | null;
  recognizedCredits: number | null;
}

export interface TeacherSectionRoster {
  section: TeacherSectionSummary;
  roster: TeacherRosterItem[];
}
