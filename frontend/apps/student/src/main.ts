import { createPortalAuthModule, createPortalRouter, mountPortalApp } from '@cms/shared';
import App from './App.vue';

const router = createPortalRouter({
  authModule: createPortalAuthModule('student'),
  routes: [
    {
      path: '/workspace',
      name: 'workspace',
      title: '选课工作区',
      component: () => import('./enrollment/EnrollmentView.vue'),
    },
    {
      path: '/timetable',
      name: 'timetable',
      title: '正式课表',
      component: () => import('./enrollment/TimetableView.vue'),
    },
    {
      path: '/progress',
      name: 'progress',
      title: '培养进度',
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
