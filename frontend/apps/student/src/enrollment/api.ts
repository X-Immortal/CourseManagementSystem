import type { AxiosInstance } from 'axios';
import { studentAuthModule } from '@/router';
import type { Term, Workspace } from './types';

// 在调用时读取客户端，路由模块与视图之间的循环引用不会在模块求值阶段触发。
function client(): AxiosInstance {
  return studentAuthModule.apiClient;
}

export async function fetchTerms(): Promise<Term[]> {
  const response = await client().get<Term[]>('/terms');
  return response.data;
}

export async function fetchWorkspace(termId: number): Promise<Workspace> {
  const response = await client().get<Workspace>('/student/workspace', { params: { termId } });
  return response.data;
}

export async function enrollSection(sectionId: number): Promise<void> {
  await client().put(`/student/enrollments/${sectionId}`);
}

export async function dropSection(sectionId: number): Promise<void> {
  await client().delete(`/student/enrollments/${sectionId}`);
}
