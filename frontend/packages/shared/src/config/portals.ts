import type { PortalDescriptor, PortalKey, UserRole } from '../types/auth';

export const DEMO_PASSWORD = 'CourseDemo2026!';

export const ROLE_LABELS: Record<UserRole, string> = {
  STUDENT: '学生',
  TEACHER: '任课教师',
  ADMIN: '教务管理员',
};

export const PORTAL_CONFIGS: Record<PortalKey, PortalDescriptor> = {
  student: {
    key: 'student',
    expectedRole: 'STUDENT',
    label: '学生选课与课表端',
    shortLabel: '学生端',
    basePath: '/student/',
    devPort: 5173,
    sampleUsername: 'student',
    defaultHomePath: '/workspace',
  },
  teacher: {
    key: 'teacher',
    expectedRole: 'TEACHER',
    label: '任课教师工作端',
    shortLabel: '教师端',
    basePath: '/teacher/',
    devPort: 5174,
    sampleUsername: 'teacher',
    defaultHomePath: '/classes',
  },
  admin: {
    key: 'admin',
    expectedRole: 'ADMIN',
    label: '教务管理员端',
    shortLabel: '管理端',
    basePath: '/admin/',
    devPort: 5175,
    sampleUsername: 'admin',
    defaultHomePath: '/offerings',
  },
};

export const PORTAL_LIST: PortalDescriptor[] = [
  PORTAL_CONFIGS.student,
  PORTAL_CONFIGS.teacher,
  PORTAL_CONFIGS.admin,
];

const DEV_PORTS = new Set(['5173', '5174', '5175']);

function getConfiguredPortalUrl(target: PortalKey): string | undefined {
  if (target === 'student') return import.meta.env.VITE_STUDENT_URL;
  if (target === 'teacher') return import.meta.env.VITE_TEACHER_URL;
  return import.meta.env.VITE_ADMIN_URL;
}

/**
 * Resolves the target portal URL for role switching across both
 * multi-port Vite dev servers (5173/5174/5175) and same-origin Nginx paths.
 */
export function getPortalUrl(target: PortalKey): string {
  const configured = getConfiguredPortalUrl(target);
  if (configured && configured.trim().length > 0) {
    return configured.trim();
  }

  const descriptor = PORTAL_CONFIGS[target];
  if (typeof window !== 'undefined') {
    const isLocalVitePorts = DEV_PORTS.has(window.location.port);
    if (import.meta.env.DEV || isLocalVitePorts) {
      return `${window.location.protocol}//${window.location.hostname}:${descriptor.devPort}${descriptor.basePath}`;
    }
  }

  return descriptor.basePath;
}
