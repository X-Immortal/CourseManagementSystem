import { createRouter, createWebHistory, type RouteRecordRaw, type Router } from 'vue-router';
import AccountSettingsView from '../components/AccountSettingsView.vue';
import PortalForgotPasswordView from '../components/PortalForgotPasswordView.vue';
import PortalLoginView from '../components/PortalLoginView.vue';
import PortalRegisterView from '../components/PortalRegisterView.vue';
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
  if (
    !trimmed.startsWith('/') ||
    trimmed.startsWith('//') ||
    trimmed.startsWith('/login') ||
    trimmed.startsWith('/register') ||
    trimmed.startsWith('/forgot-password')
  ) {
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
    {
      path: 'account',
      name: 'account',
      component: AccountSettingsView,
      props: {
        authModule,
      },
      meta: {
        title: '个人中心',
      },
    },
  ];

  const publicRoutes: RouteRecordRaw[] = [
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
      path: '/forgot-password',
      name: 'forgot-password',
      component: PortalForgotPasswordView,
      props: {
        authModule,
      },
      meta: {
        requiresAuth: false,
        title: `找回密码 · ${portalDescriptor.label}`,
      },
    },
  ];

  if (portalDescriptor.key === 'student') {
    publicRoutes.push({
      path: '/register',
      name: 'register',
      component: PortalRegisterView,
      props: {
        authModule,
      },
      meta: {
        requiresAuth: false,
        title: `注册 · ${portalDescriptor.label}`,
      },
    });
  }

  const router = createRouter({
    history: createWebHistory(import.meta.env.BASE_URL),
    routes: [
      ...publicRoutes,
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

    if (
      (to.name === 'login' || to.name === 'register' || to.name === 'forgot-password') &&
      authStore.isAuthenticated
    ) {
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
    document.title = `${pageTitle} - 学业规划与选课决策系统`;
  });

  setSessionExpiredHandler(() => {
    const current = router.currentRoute.value;
    if (
      current.name !== 'login' &&
      current.name !== 'register' &&
      current.name !== 'forgot-password'
    ) {
      void router.replace({
        name: 'login',
        query: { redirect: current.fullPath },
      });
    }
  });

  return router;
}
