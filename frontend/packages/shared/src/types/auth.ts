export type PortalKey = 'student' | 'teacher' | 'admin';

export type UserRole = 'STUDENT' | 'TEACHER' | 'ADMIN';

export type AccountStatus = 'ACTIVE' | 'DISABLED';

export type EmailCodeScene = 'REGISTER' | 'RESET_PASSWORD' | 'CHANGE_EMAIL';

export interface AuthUser {
  id: number;
  username: string;
  displayName: string;
  role: UserRole;
  mustChangePassword?: boolean;
}

export interface LoginRequest {
  username: string;
  password: string;
  captchaId?: string;
  captchaCode?: string;
}

export interface AuthResponse {
  accessToken: string;
  user: AuthUser;
}

export interface ImageCaptchaResponse {
  captchaId: string;
  imageDataUrl: string;
  expiresInSeconds: number;
}

export interface SendEmailCodeRequest {
  scene: EmailCodeScene;
  email: string;
  portal?: PortalKey;
  captchaId: string;
  captchaCode: string;
}

export interface EmailCodeDispatchResponse {
  sent: boolean;
  cooldownSeconds: number;
  expiresInSeconds: number;
  devCode?: string | null;
}

export interface RegistrationOptionsResponse {
  registrationEnabled: boolean;
  majors: string[];
  entryYears: number[];
}

export interface RegisterStudentRequest {
  username: string;
  displayName: string;
  email: string;
  emailCode: string;
  password: string;
  major?: string;
  entryYear?: number | null;
  department?: string;
  phone?: string;
  website?: string;
}

export interface ProgramSummary {
  id: number;
  code: string;
  name: string;
  major: string;
  entryYear: number;
}

export interface AccountProfile {
  id: number;
  username: string;
  displayName: string;
  role: UserRole;
  status: AccountStatus;
  department: string | null;
  major: string | null;
  entryYear: number | null;
  email: string | null;
  phone: string | null;
  mustChangePassword: boolean;
  lastLoginAt: string | null;
  passwordChangedAt: string | null;
  createdAt: string | null;
  boundProgram: ProgramSummary | null;
}

export interface UpdateProfileRequest {
  displayName: string;
  department?: string | null;
  major?: string | null;
  entryYear?: number | null;
  phone?: string | null;
  rebindProgram?: boolean;
}

export interface ChangeEmailRequest {
  newEmail: string;
  emailCode: string;
  currentPassword: string;
}

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

export interface ResetPasswordRequest {
  email: string;
  emailCode: string;
  newPassword: string;
}

export interface AdminAccountPage {
  items: AccountProfile[];
  total: number;
  page: number;
  size: number;
}

export interface AdminCreateAccountRequest {
  username: string;
  displayName: string;
  role: UserRole;
  password?: string;
  department?: string | null;
  major?: string | null;
  entryYear?: number | null;
  email?: string | null;
  phone?: string | null;
  mustChangePassword?: boolean;
}

export interface AdminUpdateAccountRequest {
  displayName: string;
  department?: string | null;
  major?: string | null;
  entryYear?: number | null;
  email?: string | null;
  phone?: string | null;
  rebindProgram?: boolean;
}

export interface AdminPasswordResult {
  account: AccountProfile;
  temporaryPassword: string;
}

export interface ProblemDetail {
  code?: string;
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  captchaRequired?: boolean;
  accountLocked?: boolean;
  retryAfterSeconds?: number;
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
