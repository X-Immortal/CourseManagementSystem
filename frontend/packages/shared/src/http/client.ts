import axios, {
  AxiosError,
  AxiosHeaders,
  type AxiosInstance,
  type InternalAxiosRequestConfig,
} from 'axios';
import type { PortalKey, ProblemDetail } from '../types/auth';

export const X_REQUESTED_WITH_HEADER = 'X-Requested-With';
export const X_REQUESTED_WITH_VALUE = 'CourseManagementSystem';

export interface ApiClientOptions {
  portal: PortalKey;
  baseURL?: string;
  getAccessToken: () => string | null;
  refreshAccessToken: () => Promise<string>;
  onAuthFailure: () => void;
}

interface RetryableRequestConfig extends InternalAxiosRequestConfig {
  _retry?: boolean;
}

export class ApiClientError extends Error {
  readonly status?: number;
  readonly problemDetail?: ProblemDetail;
  readonly isNetworkError: boolean;

  constructor(
    message: string,
    options?: {
      status?: number;
      problemDetail?: ProblemDetail;
      isNetworkError?: boolean;
    },
  ) {
    super(message);
    this.name = 'ApiClientError';
    this.status = options?.status;
    this.problemDetail = options?.problemDetail;
    this.isNetworkError = options?.isNetworkError ?? false;
  }
}

function isProblemDetailObject(value: unknown): value is ProblemDetail {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

export function toApiClientError(error: unknown): ApiClientError {
  if (error instanceof ApiClientError) {
    return error;
  }

  if (axios.isAxiosError(error)) {
    const axiosError = error as AxiosError<unknown>;
    const status = axiosError.response?.status;
    const data = axiosError.response?.data;

    if (isProblemDetailObject(data)) {
      const detail = typeof data.detail === 'string' ? data.detail.trim() : '';
      const title = typeof data.title === 'string' ? data.title.trim() : '';
      const message =
        detail || title || (status ? `请求失败（HTTP ${status}）` : '请求失败，请稍后重试');
      return new ApiClientError(message, {
        status,
        problemDetail: data,
        isNetworkError: !axiosError.response,
      });
    }

    if (typeof data === 'string' && data.trim().length > 0) {
      return new ApiClientError(data.trim(), {
        status,
        isNetworkError: !axiosError.response,
      });
    }

    if (axiosError.response) {
      return new ApiClientError(`请求失败（HTTP ${axiosError.response.status}）`, {
        status: axiosError.response.status,
        isNetworkError: false,
      });
    }

    if (axiosError.code === 'ECONNABORTED') {
      return new ApiClientError('请求超时，请检查网络连接后重试', {
        isNetworkError: true,
      });
    }

    return new ApiClientError('无法连接到后端服务，请确认服务已启动', {
      isNetworkError: true,
    });
  }

  if (error instanceof Error) {
    return new ApiClientError(error.message);
  }

  return new ApiClientError('发生未知错误，请稍后重试');
}

function isAuthEndpoint(url: string | undefined, portal: PortalKey): boolean {
  if (!url) return false;
  const normalized = url.split('?')[0] ?? '';
  return (
    normalized.endsWith(`/auth/${portal}/login`) ||
    normalized.endsWith(`/auth/${portal}/refresh`) ||
    normalized.endsWith(`/auth/${portal}/logout`) ||
    normalized.endsWith(`/auth/${portal}/password/reset`) ||
    normalized.endsWith('/auth/student/register') ||
    normalized.endsWith('/auth/student/registration-options') ||
    normalized.endsWith('/auth/captcha') ||
    normalized.endsWith('/auth/email-code')
  );
}

function isTokenExemptEndpoint(url: string | undefined, portal: PortalKey): boolean {
  if (!url) return false;
  const normalized = url.split('?')[0] ?? '';
  return (
    normalized.endsWith(`/auth/${portal}/login`) ||
    normalized.endsWith(`/auth/${portal}/refresh`) ||
    normalized.endsWith(`/auth/${portal}/password/reset`) ||
    normalized.endsWith('/auth/student/register') ||
    normalized.endsWith('/auth/student/registration-options') ||
    normalized.endsWith('/auth/captcha') ||
    normalized.endsWith('/auth/email-code')
  );
}

function requiresRequestedWithHeader(method: string | undefined): boolean {
  const upper = (method ?? 'GET').toUpperCase();
  return upper === 'POST' || upper === 'PUT' || upper === 'PATCH' || upper === 'DELETE';
}

export function createApiClient(options: ApiClientOptions): AxiosInstance {
  const client = axios.create({
    baseURL: options.baseURL ?? '/api',
    withCredentials: true,
    timeout: 15000,
    headers: {
      Accept: 'application/json, application/problem+json',
    },
  });

  client.interceptors.request.use((config) => {
    const headers = AxiosHeaders.from(config.headers);

    if (requiresRequestedWithHeader(config.method)) {
      headers.set(X_REQUESTED_WITH_HEADER, X_REQUESTED_WITH_VALUE);
    }

    if (!isTokenExemptEndpoint(config.url, options.portal)) {
      const token = options.getAccessToken();
      if (token) {
        headers.set('Authorization', `Bearer ${token}`);
      }
    }

    config.headers = headers;
    return config;
  });

  client.interceptors.response.use(
    (response) => response,
    async (error: unknown) => {
      if (!axios.isAxiosError(error) || !error.config) {
        return Promise.reject(toApiClientError(error));
      }

      const originalRequest = error.config as RetryableRequestConfig;
      const status = error.response?.status;

      if (
        status === 401 &&
        !originalRequest._retry &&
        !isAuthEndpoint(originalRequest.url, options.portal)
      ) {
        originalRequest._retry = true;
        try {
          const newToken = await options.refreshAccessToken();
          const headers = AxiosHeaders.from(originalRequest.headers);
          headers.set('Authorization', `Bearer ${newToken}`);
          originalRequest.headers = headers;
          return client.request(originalRequest);
        } catch (refreshError) {
          const failure = toApiClientError(refreshError);
          if (failure.status === 401) options.onAuthFailure();
          return Promise.reject(failure);
        }
      }

      return Promise.reject(toApiClientError(error));
    },
  );

  return client;
}

export function apiErrorMessage(error: unknown): string {
  return toApiClientError(error).message;
}
