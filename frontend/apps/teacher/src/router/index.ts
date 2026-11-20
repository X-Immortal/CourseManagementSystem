import {
  createPortalAuthModule,
  createPortalRouter,
  ChangeBoard,
  type PortalRouteDefinition,
} from '@cms/shared';
export const teacherAuthModule = createPortalAuthModule('teacher');
export const teacherRoutes: PortalRouteDefinition[] = [
  {
    path: '/classes',
    name: 'teacher-classes',
    title: '任课教学班',
    component: () => import('../views/CatalogView.vue'),
    alias: ['/syllabus'],
  },
  { path: '/changes', name: 'teacher-changes', title: '教学变更申请', component: ChangeBoard },
  {
    path: '/results',
    name: 'teacher-results',
    title: '修读结果提交',
    component: () => import('../views/ProgressView.vue'),
  },
];
export const router = createPortalRouter({ authModule: teacherAuthModule, routes: teacherRoutes });
