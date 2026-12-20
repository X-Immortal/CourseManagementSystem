import { createPortalAuthModule, createPortalRouter, mountPortalApp } from '@cms/shared';

const router = createPortalRouter({
  authModule: createPortalAuthModule('admin'),
  routes: [
    {
      path: '/overview',
      name: 'overview',
      title: '系统概览',
      component: () => import('./views/OverviewView.vue'),
    },
    {
      path: '/accounts',
      name: 'accounts',
      title: '账号管理',
      component: () => import('./views/AccountsView.vue'),
    },
    {
      path: '/offerings',
      name: 'offerings',
      title: '课程与开课库',
      component: () => import('./views/CatalogView.vue'),
    },
    {
      path: '/programs',
      name: 'programs',
      title: '培养方案库',
      component: () => import('./views/ProgressView.vue'),
    },
    {
      path: '/activity',
      name: 'activity',
      title: '操作日志',
      component: () => import('@cms/shared/activity'),
    },
  ],
});

mountPortalApp(router);
