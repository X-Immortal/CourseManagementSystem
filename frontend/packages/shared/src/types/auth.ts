export type PortalKey = 'student' | 'teacher' | 'admin';

export type UserRole = 'STUDENT' | 'TEACHER' | 'ADMIN';

export interface AuthUser {
  id: string | number;
  username: string;
  displayName: string;
  role: UserRole;
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface AuthResponse {
  accessToken: string;
  user: AuthUser;
}

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  [key: string]: unknown;
}

export interface PortalRouteMeta {
  title: string;
  summary: string;
  section?: string;
}

export interface PortalRouteDefinition {
  path: string;
  name: string;
  title: string;
  summary: string;
  section?: string;
}

export interface PortalDescriptor {
  key: PortalKey;
  expectedRole: UserRole;
  label: string;
  shortLabel: string;
  basePath: '/student/' | '/teacher/' | '/admin/';
  devPort: 5173 | 5174 | 5175;
  sampleUsername: string;
  defaultHomePath: string;
}
