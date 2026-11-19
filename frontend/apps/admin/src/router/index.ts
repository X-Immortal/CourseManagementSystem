import {
  createPortalAuthModule,
  createPortalRouter,
  type PortalRouteDefinition,
} from '@cms/shared';

export const adminAuthModule = createPortalAuthModule('admin');

export const adminRoutes: PortalRouteDefinition[] = [
  {
    path: '/offerings',
    name: 'admin-offerings',
    title: '学期开课与发布',
    summary: '保留为学期教学班、多段上课安排维护与发布前预览核查的路由扩展点。',
  },
  {
    path: '/catalog',
    name: 'admin-catalog',
    title: '课程目录与方案',
    summary: '保留为课程基本信息、培养方案版本与要求类别维护的路由扩展点。',
  },
  {
    path: '/rounds',
    name: 'admin-rounds',
    title: '选课轮次与规则',
    summary: '保留为补选轮次时段、面向对象资格与容量例外规则配置的路由扩展点。',
  },
  {
    path: '/reviews',
    name: 'admin-reviews',
    title: '变更审核与确认',
    summary: '保留为教学变更审核发布、修读结果复核确认与更正留痕的路由扩展点。',
  },
];

export const router = createPortalRouter({
  authModule: adminAuthModule,
  routes: adminRoutes,
});
