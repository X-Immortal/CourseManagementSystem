import type { AxiosInstance } from 'axios';
import type {
  AccountProfile,
  AccountStatus,
  AdminAccountPage,
  AdminCreateAccountRequest,
  AdminPasswordResult,
  AdminUpdateAccountRequest,
  AuthResponse,
  ChangeEmailRequest,
  ChangePasswordRequest,
  EmailCodeDispatchResponse,
  ImageCaptchaResponse,
  PortalKey,
  RegistrationOptionsResponse,
  ResetPasswordRequest,
  SendEmailCodeRequest,
  UpdateProfileRequest,
} from '../types/auth';

export function createAccountApi(api: AxiosInstance, portal: PortalKey) {
  return {
    async fetchCaptcha(): Promise<ImageCaptchaResponse> {
      const { data } = await api.get<ImageCaptchaResponse>('/auth/captcha');
      return data;
    },

    async sendEmailCode(payload: SendEmailCodeRequest): Promise<EmailCodeDispatchResponse> {
      const { data } = await api.post<EmailCodeDispatchResponse>('/auth/email-code', {
        ...payload,
        portal: payload.portal ?? portal,
      });
      return data;
    },

    async fetchRegistrationOptions(): Promise<RegistrationOptionsResponse> {
      const { data } = await api.get<RegistrationOptionsResponse>(
        '/auth/student/registration-options',
      );
      return data;
    },

    async resetPassword(payload: ResetPasswordRequest): Promise<void> {
      await api.post(`/auth/${portal}/password/reset`, payload);
    },

    async fetchProfile(): Promise<AccountProfile> {
      const { data } = await api.get<AccountProfile>('/account/profile');
      return data;
    },

    async updateProfile(payload: UpdateProfileRequest): Promise<AccountProfile> {
      const { data } = await api.patch<AccountProfile>('/account/profile', payload);
      return data;
    },

    async changeEmail(payload: ChangeEmailRequest): Promise<AccountProfile> {
      const { data } = await api.post<AccountProfile>('/account/email', payload);
      return data;
    },

    async changePassword(payload: ChangePasswordRequest): Promise<AuthResponse> {
      const { data } = await api.post<AuthResponse>(`/auth/${portal}/password`, payload);
      return data;
    },

    async revokeOtherSessions(): Promise<AuthResponse> {
      const { data } = await api.post<AuthResponse>(`/auth/${portal}/revoke-others`);
      return data;
    },

    async adminListAccounts(params: {
      role?: string;
      status?: string;
      major?: string;
      entryYear?: number;
      keyword?: string;
      page?: number;
      size?: number;
    }): Promise<AdminAccountPage> {
      const { data } = await api.get<AdminAccountPage>('/admin/accounts', { params });
      return data;
    },

    async adminCreateAccount(payload: AdminCreateAccountRequest): Promise<AdminPasswordResult> {
      const { data } = await api.post<AdminPasswordResult>('/admin/accounts', payload);
      return data;
    },

    async adminUpdateAccount(
      id: number,
      payload: AdminUpdateAccountRequest,
    ): Promise<AccountProfile> {
      const { data } = await api.patch<AccountProfile>(`/admin/accounts/${id}`, payload);
      return data;
    },

    async adminToggleStatus(id: number, status: AccountStatus): Promise<AccountProfile> {
      const { data } = await api.post<AccountProfile>(`/admin/accounts/${id}/status`, { status });
      return data;
    },

    async adminResetPassword(id: number, password?: string): Promise<AdminPasswordResult> {
      const { data } = await api.post<AdminPasswordResult>(
        `/admin/accounts/${id}/reset-password`,
        password ? { password } : {},
      );
      return data;
    },
  };
}
