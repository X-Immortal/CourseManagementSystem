import {
  createPortalAuthModule,
  createPortalRouter,
  ChangeBoard,
  type PortalRouteDefinition,
} from '@cms/shared';
export const adminAuthModule = createPortalAuthModule('admin');
export const adminRoutes: PortalRouteDefinition[] = [
  {
    path: '/offerings',
    name: 'admin-offerings',
    title: '课程与开课管理',
    component: () => import('../views/CatalogView.vue'),
    alias: ['/catalog', '/rounds'],
  },
  { path: '/reviews', name: 'admin-reviews', title: '教学变更审核', component: ChangeBoard },
  {
    path: '/results',
    name: 'admin-results',
    title: '成绩与培养方案',
    component: () => import('../views/ProgressView.vue'),
  },
];
export const router = createPortalRouter({ authModule: adminAuthModule, routes: adminRoutes });
