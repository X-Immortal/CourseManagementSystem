import {
  createPortalAuthModule,
  createPortalRouter,
  type PortalRouteDefinition,
} from '@cms/shared';

export const teacherAuthModule = createPortalAuthModule('teacher');

export const teacherRoutes: PortalRouteDefinition[] = [
  {
    path: '/classes',
    name: 'teacher-classes',
    title: '任课教学班与名单',
    summary: '保留为教师本人负责的教学班列表、上课安排与实时选课名单的路由扩展点。',
  },
  {
    path: '/syllabus',
    name: 'teacher-syllabus',
    title: '大纲与教学周历',
    summary: '保留为课程大纲、考核构成说明与教学周历维护的路由扩展点。',
  },
  {
    path: '/changes',
    name: 'teacher-changes',
    title: '教学变更申请',
    summary: '保留为停课、调课与地点变更提议提交及审核状态追踪的路由扩展点。',
  },
  {
    path: '/results',
    name: 'teacher-results',
    title: '修读结果提交',
    summary: '保留为教学班学生成绩与课程完成记录录入提交的路由扩展点。',
  },
];

export const router = createPortalRouter({
  authModule: teacherAuthModule,
  routes: teacherRoutes,
});
