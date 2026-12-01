import { createRouter, createWebHistory, type RouteRecordRaw, type Router } from 'vue-router';
import PortalLoginView from '../components/PortalLoginView.vue';
import PortalShell from '../components/PortalShell.vue';
import type { PortalAuthModule } from '../stores/auth';
import type { PortalRouteDefinition } from '../types/auth';

export interface CreatePortalRouterOptions {
  authModule: PortalAuthModule;
  routes: PortalRouteDefinition[];
}

export function sanitizeRedirectPath(redirect: unknown, fallback: string): string {
  if (typeof redirect !== 'string') {
    return fallback;
  }
  const trimmed = redirect.trim();
  if (!trimmed.startsWith('/') || trimmed.startsWith('//') || trimmed.startsWith('/login')) {
    return fallback;
  }
  return trimmed;
}

export function createPortalRouter(options: CreatePortalRouterOptions): Router {
  const { authModule, routes: routeDefs } = options;
  const { portalDescriptor, useAuthStore, setSessionExpiredHandler } = authModule;

  const childRoutes: RouteRecordRaw[] = [
    {
      path: '',
      redirect: portalDescriptor.defaultHomePath,
    },
    ...routeDefs.map<RouteRecordRaw>((def) => ({
      path: def.path.replace(/^\//, ''),
      name: def.name,
      ...(def.alias && { alias: def.alias }),
      component: def.component,
      meta: {
        title: def.title,
      },
    })),
  ];

  const router = createRouter({
    history: createWebHistory(import.meta.env.BASE_URL),
    routes: [
      {
        path: '/login',
        name: 'login',
        component: PortalLoginView,
        props: {
          authModule,
        },
        meta: {
          requiresAuth: false,
          title: `登录 · ${portalDescriptor.label}`,
        },
      },
      {
        path: '/',
        component: PortalShell,
        props: {
          authModule,
          navItems: routeDefs,
        },
        meta: {
          requiresAuth: true,
        },
        children: childRoutes,
      },
      {
        path: '/:pathMatch(.*)*',
        redirect: portalDescriptor.defaultHomePath,
      },
    ],
  });

  router.beforeEach(async (to, from) => {
    const authStore = useAuthStore();
    await authStore.ensureInitialized();

    const requiresAuth = to.matched.some((record) => record.meta.requiresAuth);
    if (requiresAuth && !authStore.isAuthenticated) {
      return {
        name: 'login',
        query:
          to.fullPath && to.fullPath !== '/' && to.fullPath !== portalDescriptor.defaultHomePath
            ? { redirect: to.fullPath }
            : undefined,
      };
    }

    if (to.name === 'login' && authStore.isAuthenticated) {
      return sanitizeRedirectPath(to.query.redirect, portalDescriptor.defaultHomePath);
    }

    if (requiresAuth && to.query.termId === undefined && typeof from.query.termId === 'string') {
      return {
        path: to.path,
        query: { ...to.query, termId: from.query.termId },
        hash: to.hash,
        replace: true,
      };
    }
    return true;
  });

  router.afterEach((to) => {
    const pageTitle = typeof to.meta.title === 'string' ? to.meta.title : portalDescriptor.label;
    document.title = `${pageTitle} - 高校课程与选课管理系统`;
  });

  setSessionExpiredHandler(() => {
    const current = router.currentRoute.value;
    if (current.name !== 'login') {
      void router.replace({
        name: 'login',
        query: { redirect: current.fullPath },
      });
    }
  });

  return router;
}
