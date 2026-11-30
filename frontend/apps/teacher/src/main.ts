import { createPortalAuthModule, createPortalRouter, mountPortalApp } from '@cms/shared';
import App from './App.vue';

const router = createPortalRouter({
  authModule: createPortalAuthModule('teacher'),
  routes: [
    {
      path: '/classes',
      name: 'classes',
      title: '我的教学班',
      component: () => import('./views/CatalogView.vue'),
    },
    {
      path: '/changes',
      name: 'changes',
      title: '教学变更',
      component: () => import('@cms/shared/teaching'),
    },
    {
      path: '/results',
      name: 'results',
      title: '成绩录入',
      component: () => import('./views/ProgressView.vue'),
    },
    {
      path: '/activity',
      name: 'activity',
      title: '操作记录',
      component: () => import('@cms/shared/activity'),
    },
  ],
});

mountPortalApp({ rootComponent: App, router });
