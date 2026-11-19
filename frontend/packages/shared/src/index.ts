export { default as ExtensionPlaceholderView } from './components/ExtensionPlaceholderView.vue';
export { default as PortalLoginView } from './components/PortalLoginView.vue';
export { default as PortalShell } from './components/PortalShell.vue';
export { mountPortalApp, type MountPortalAppOptions } from './bootstrap/createPortalApp';
export {
  DEMO_PASSWORD,
  PORTAL_CONFIGS,
  PORTAL_LIST,
  ROLE_LABELS,
  getPortalUrl,
} from './config/portals';
export {
  ApiClientError,
  X_REQUESTED_WITH_HEADER,
  X_REQUESTED_WITH_VALUE,
  createApiClient,
  toApiClientError,
  type ApiClientOptions,
} from './http/client';
export {
  createPortalRouter,
  sanitizeRedirectPath,
  type CreatePortalRouterOptions,
} from './router/createPortalRouter';
export { createPortalAuthModule, type PortalAuthModule } from './stores/auth';
export type {
  AuthResponse,
  AuthUser,
  LoginRequest,
  PortalDescriptor,
  PortalKey,
  PortalRouteDefinition,
  PortalRouteMeta,
  ProblemDetail,
  UserRole,
} from './types/auth';
