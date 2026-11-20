import {
  createPortalAuthModule,
  createPortalRouter,
  type PortalRouteDefinition,
} from '@cms/shared';
export const studentAuthModule = createPortalAuthModule('student');
export const studentRoutes: PortalRouteDefinition[] = [
  {
    path: '/workspace',
    name: 'student-workspace',
    title: '选课工作区',
    component: () => import('../enrollment/EnrollmentView.vue'),
    alias: ['/courses'],
  },
  {
    path: '/timetable',
    name: 'student-timetable',
    title: '我的课表与变更',
    component: () => import('../enrollment/TimetableView.vue'),
  },
  {
    path: '/program',
    name: 'student-program',
    title: '培养方案与进度',
    component: () => import('../views/ProgressView.vue'),
  },
];
export const router = createPortalRouter({ authModule: studentAuthModule, routes: studentRoutes });
