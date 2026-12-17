import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import type { AxiosInstance } from 'axios';
import { PORTAL_CONFIGS, ROLE_LABELS } from '../config/portals';
import { ApiClientError, createApiClient, toApiClientError } from '../http/client';
import type {
  AuthResponse,
  AuthUser,
  LoginRequest,
  PortalKey,
  RegisterStudentRequest,
} from '../types/auth';

export function createPortalAuthModule(portal: PortalKey) {
  const portalDescriptor = PORTAL_CONFIGS[portal];
  let inFlightRefresh: Promise<AuthResponse> | null = null;
  let sessionExpiredCallback: (() => void) | null = null;

  const useAuthStore = defineStore(`auth-${portal}`, () => {
    const accessToken = ref<string | null>(null);
    const user = ref<AuthUser | null>(null);
    const initialized = ref(false);
    const authNotice = ref<string | null>(null);

    const isAuthenticated = computed(() => Boolean(accessToken.value && user.value));

    function setSession(payload: AuthResponse): void {
      if (payload.user.role !== portalDescriptor.expectedRole) {
        clearSession();
        throw new ApiClientError(
          `当前账号角色为${ROLE_LABELS[payload.user.role]}（${payload.user.role}），无法进入${portalDescriptor.shortLabel}，请切换对应入口。`,
        );
      }
      accessToken.value = payload.accessToken;
      user.value = payload.user;
      initialized.value = true;
      authNotice.value = null;
    }

    function clearSession(notice?: string): void {
      accessToken.value = null;
      user.value = null;
      initialized.value = true;
      authNotice.value = notice ?? null;
    }

    async function login(credentials: LoginRequest): Promise<AuthResponse> {
      const response = await apiClient.post<AuthResponse>(`/auth/${portal}/login`, {
        username: credentials.username.trim(),
        password: credentials.password,
        ...(credentials.captchaId ? { captchaId: credentials.captchaId } : {}),
        ...(credentials.captchaCode ? { captchaCode: credentials.captchaCode.trim() } : {}),
      });
      setSession(response.data);
      return response.data;
    }

    async function register(payload: RegisterStudentRequest): Promise<AuthResponse> {
      const response = await apiClient.post<AuthResponse>('/auth/student/register', payload);
      setSession(response.data);
      return response.data;
    }

    function applySession(payload: AuthResponse): void {
      setSession(payload);
    }

    function updateDisplayName(displayName: string): void {
      if (user.value) {
        user.value = { ...user.value, displayName };
      }
    }

    async function refresh(): Promise<AuthResponse> {
      if (inFlightRefresh) {
        return inFlightRefresh;
      }

      inFlightRefresh = (async () => {
        try {
          const response = await apiClient.post<AuthResponse>(`/auth/${portal}/refresh`);
          setSession(response.data);
          return response.data;
        } catch (error) {
          const failure = toApiClientError(error);
          if (failure.status === 401) clearSession();
          throw failure;
        } finally {
          inFlightRefresh = null;
        }
      })();

      return inFlightRefresh;
    }

    async function ensureInitialized(): Promise<void> {
      if (initialized.value) {
        return;
      }
      try {
        await refresh();
      } catch {
        // Initial anonymous visit without a valid refresh cookie stays unauthenticated.
      }
    }

    async function logout(): Promise<void> {
      await apiClient.post(`/auth/${portal}/logout`);
      clearSession();
    }

    return {
      accessToken,
      user,
      initialized,
      authNotice,
      isAuthenticated,
      login,
      register,
      applySession,
      updateDisplayName,
      refresh,
      ensureInitialized,
      logout,
      clearSession,
    };
  });

  const apiClient: AxiosInstance = createApiClient({
    portal,
    getAccessToken: () => useAuthStore().accessToken,
    refreshAccessToken: async () => {
      const result = await useAuthStore().refresh();
      return result.accessToken;
    },
    onAuthFailure: () => {
      useAuthStore().clearSession('登录状态已过期，请重新登录');
      sessionExpiredCallback?.();
    },
  });

  function setSessionExpiredHandler(handler: () => void): void {
    sessionExpiredCallback = handler;
  }

  return {
    portalDescriptor,
    useAuthStore,
    apiClient,
    setSessionExpiredHandler,
  };
}

export type PortalAuthModule = ReturnType<typeof createPortalAuthModule>;
