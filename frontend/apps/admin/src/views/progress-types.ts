export interface AdminResultItem {
  resultId: number;
  studentId: number;
  studentUsername: string;
  studentName: string;
  studentMajor: string;
  studentEntryYear: number;
  termId: number;
  termName: string;
  courseId: number;
  courseCode: string;
  courseName: string;
  sectionId?: number;
  classCode?: string;
  teacherName: string;
  score?: number;
  gradeLabel: string;
  passed: boolean;
  status: 'DRAFT' | 'SUBMITTED' | 'CONFIRMED' | 'RETURNED';
  catalogCredits: number;
  recognizedCredits?: number;
  suggestedRecognizedCredits: number;
  categoryId?: number;
  categoryPath: string;
  suggestedCategoryId?: number;
  suggestedCategoryPath: string;
  recognitionStatus: 'NORMAL' | 'PENDING_RECOGNITION';
  recognitionRule: string;
  suggestedRecognitionRule: string;
  pendingReason: string;
  teacherNote: string;
  reviewNote: string;
  submittedAt: string;
  confirmedByName: string;
  confirmedAt?: string;
  correctionCount: number;
}

export interface CorrectionLogItem {
  id: number;
  resultId: number;
  prevScore?: number;
  newScore?: number;
  prevPassed?: boolean;
  newPassed?: boolean;
  prevRecognizedCredits?: number;
  newRecognizedCredits?: number;
  prevCategoryId?: number;
  prevCategoryPath: string;
  newCategoryId?: number;
  newCategoryPath: string;
  prevRecognitionStatus: string;
  newRecognitionStatus: string;
  prevRecognitionRule: string;
  newRecognitionRule: string;
  reason: string;
  correctedBy: number;
  correctedByName: string;
  correctedAt: string;
}

export interface AdminResultWorkspace {
  terms: { id: number; name: string }[];
  students: {
    id: number;
    username: string;
    displayName: string;
    major: string;
    entryYear: number;
  }[];
  courses: { id: number; code: string; name: string }[];
  categories: {
    id: number;
    programId: number;
    programName: string;
    name: string;
    fullPath: string;
  }[];
  records: AdminResultItem[];
}
