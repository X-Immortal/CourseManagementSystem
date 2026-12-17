import { createPortalAuthModule, createPortalRouter, mountPortalApp } from '@cms/shared';

const router = createPortalRouter({
  authModule: createPortalAuthModule('admin'),
  routes: [
    {
      path: '/offerings',
      name: 'offerings',
      title: '开课管理',
      component: () => import('./views/CatalogView.vue'),
    },
    {
      path: '/reviews',
      name: 'reviews',
      title: '变更审批',
      component: () => import('@cms/shared/teaching'),
    },
    {
      path: '/results',
      name: 'results',
      title: '培养与成绩',
      component: () => import('./views/ProgressView.vue'),
    },
    {
      path: '/accounts',
      name: 'accounts',
      title: '账号管理',
      component: () => import('./views/AccountsView.vue'),
    },
    {
      path: '/activity',
      name: 'activity',
      title: '操作记录',
      component: () => import('@cms/shared/activity'),
    },
  ],
});

mountPortalApp(router);
