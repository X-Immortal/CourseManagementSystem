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
    title: '选课与课表工作区',
    summary: '保留为课程检索、候选课表叠加预览与正式选退并排工作区的路由扩展点。',
  },
  {
    path: '/courses',
    name: 'student-courses',
    title: '全校开课查询',
    summary: '保留为全校课程目录、教学班对比与考核摘要查询的路由扩展点。',
  },
  {
    path: '/timetable',
    name: 'student-timetable',
    title: '我的课表与变更',
    summary: '保留为正式已选列表、周/学期课表与已发布教学变更通知的路由扩展点。',
  },
  {
    path: '/program',
    name: 'student-program',
    title: '培养方案与进度',
    summary: '保留为培养方案版本、分类要求与认定学分追溯明细的路由扩展点。',
  },
];

export const router = createPortalRouter({
  authModule: studentAuthModule,
  routes: studentRoutes,
});
