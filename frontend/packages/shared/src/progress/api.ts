import type { AxiosInstance } from 'axios';
import type {
  Change,
  CourseGroup,
  Decision,
  Entry,
  Grade,
  NewVersion,
  NewCourseGroup,
  Options,
  Overview,
  Plan,
  Roster,
  Section,
} from './types';

export function progressApi(api: AxiosInstance) {
  return {
    overview: async (termId: number) =>
      (await api.get<Overview>('/student/progress', { params: { termId } })).data,
    history: async (role: 'admin' | 'student', id: number) =>
      (
        await api.get<Change[]>(
          (role === 'student' ? '/student/progress/results/' : '/admin/results/') + id + '/history',
        )
      ).data,
    sections: async (termId: number) =>
      (await api.get<Section[]>('/teacher/results/sections', { params: { termId } })).data,
    roster: async (section: number) =>
      (await api.get<Roster[]>('/teacher/results/sections/' + section + '/roster')).data,
    save: (section: number, student: number, grade: Grade, submit: boolean) => {
      const path = '/teacher/results/sections/' + section + '/students/' + student;
      return submit ? api.post(path + '/submit', grade) : api.put(path, grade);
    },
    entries: async (termId: number) =>
      (await api.get<Entry[]>('/admin/results', { params: { termId } })).data,
    options: async () => (await api.get<Options>('/admin/programs')).data,
    plan: async (id: number) => (await api.get<Plan>('/admin/programs/' + id)).data,
    groupOptions: async () => (await api.get<CourseGroup[]>('/admin/programs/course-groups')).data,
    saveGroups: async (groups: NewCourseGroup[]) =>
      (await api.put<CourseGroup[]>('/admin/programs/course-groups', groups)).data,
    publish: async (plan: NewVersion) => (await api.post<number>('/admin/programs', plan)).data,
    bind: (studentId: number, versionId: number) =>
      api.put('/admin/programs/students/' + studentId, { versionId }),
    register: (
      studentId: number,
      termId: number,
      courseId: number,
      grade: Grade,
      decision: Decision | null,
    ) => api.post('/admin/results', { studentId, termId, courseId, grade, decision }),
    confirm: (id: number, decision: Decision | null) =>
      api.post('/admin/results/' + id + '/confirm', { decision }),
    sendBack: (id: number, reason: string) =>
      api.post('/admin/results/' + id + '/return', { reason }),
    correct: (id: number, grade: Grade, decision: Decision | null, reason: string) =>
      api.post('/admin/results/' + id + '/correct', { grade, decision, reason }),
  };
}
