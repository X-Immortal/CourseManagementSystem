export type PortalKey = 'student' | 'teacher' | 'admin';

export type UserRole = 'STUDENT' | 'TEACHER' | 'ADMIN';

export interface AuthUser {
  id: number;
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
  code?: string;
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  [key: string]: unknown;
}

export interface PortalRouteDefinition {
  alias?: string[];
  component:
    | import('vue-router').RouteComponent
    | (() => Promise<{ default: import('vue-router').RouteComponent }>);
  path: string;
  name: string;
  title: string;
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
