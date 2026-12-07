import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import { providerSlug, type SocialProvider } from "@/shared/auth/socialProviders";

/* 계정 설정: 로그인 수단 · 약관 동의 · 푸시 알림 · 디바이스 · 탈퇴 */

export type TermsType = "SERVICE" | "PRIVACY" | "MARKETING";

export interface Agreement {
  type: TermsType;
  title: string;
  required: boolean;
  version: string;
  agreed: boolean;
  agreedAt: string | null;
}

export type NotificationItem = "like" | "comment" | "follow" | "message" | "planReminder";

/** 일정 알림 시각 (#479): 방문할 날의 전날 · 당일과 한국 시간 정각(6~23시). 기본은 전날 20시 */
export interface PlanReminderTime {
  day: "DAY_BEFORE" | "SAME_DAY";
  hour: number;
}

/** 푸시 알림 설정. 마케팅 수신(이벤트 · 혜택)은 여기에 없습니다. 약관 동의 기록이 기준이라 화면이 약관 API(useUpdateAgreement)로 바꿉니다. */
export interface NotificationSettings {
  pushEnabled: boolean;
  items: Record<NotificationItem, boolean>;
  /** 일정 알림이 오는 시각. 알림 목록에 남는 시각이기도 해서 푸시를 꺼도 쓰입니다 */
  planReminderTime: PlanReminderTime;
}

/** 푸시를 받는 기기 (common 5.21). '이 기기'인지는 서버가 모르므로 화면이 thisDeviceId()와 비교합니다 */
export interface Device {
  id: string;
  name: string;
  platform: "IOS" | "ANDROID" | "WEB";
  pushEnabled: boolean;
  lastActiveAt: string;
  createdAt: string;
}

/** 연결된 소셜 로그인 수단. 이메일은 제공자가 주지 않으면 null. 목록은 연결한 순서입니다. */
export interface SocialAccount {
  provider: SocialProvider;
  email: string | null;
  connectedAt: string;
  /** 해제할 수 있는지. 가입할 때 사용한 수단(가장 먼저 연결된 것)은 서버가 false로 줍니다. */
  canUnlink: boolean;
}

export const accountKeys = {
  socialAccounts: ["me", "social-accounts"] as const,
  agreements: ["me", "agreements"] as const,
  notifications: ["me", "notification-settings"] as const,
  devices: ["me", "devices"] as const,
};

export const useSocialAccounts = () =>
  useQuery({ queryKey: accountKeys.socialAccounts, queryFn: () => http.get<SocialAccount[]>("/me/social-accounts") });

/**
 * 계정 추가 연결 시작. 로그인한 상태에서 서버가 이 회원 전용의 1회용 연결 주소를 만들어 주고,
 * 그 주소로 이동해 제공자 인증(추가 인증)을 마치면 서버가 /settings/login-methods?linked= 또는 ?error=로 돌려보냅니다.
 */
export const useStartSocialLink = () =>
  useMutation({
    mutationFn: (provider: SocialProvider) =>
      http.post<{ authorizationUrl: string }>(`/me/social-accounts/${providerSlug(provider)}`),
  });

/** 연결 해제. 가입할 때 사용한 수단이면 409 SIGNUP_METHOD_CANNOT_BE_UNLINKED, 연결되지 않았으면 404 SOCIAL_ACCOUNT_NOT_LINKED */
export function useUnlinkSocialAccount() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (provider: SocialProvider) => http.delete<void>(`/me/social-accounts/${providerSlug(provider)}`),
    onSettled: () => qc.invalidateQueries({ queryKey: accountKeys.socialAccounts }),
  });
}

export const useAgreements = () => useQuery({ queryKey: accountKeys.agreements, queryFn: () => http.get<Agreement[]>("/me/agreements") });

export function useUpdateAgreement() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { type: TermsType; agreed: boolean }) => http.patch<Agreement[]>("/me/agreements", input),
    onSuccess: (list) => qc.setQueryData(accountKeys.agreements, list),
  });
}

export const useNotificationSettings = () =>
  useQuery({ queryKey: accountKeys.notifications, queryFn: () => http.get<NotificationSettings>("/me/notification-settings") });

/**
 * 바꾸는 즉시 캐시에 반영하고(낙관적), 실패하면 되돌립니다. 화면은 캐시 전체를 PUT하므로,
 * 응답 전에 연달아 바꿔도 다음 요청에 앞의 변경이 실립니다.
 * 응답은 마지막 요청의 것만 캐시에 써서, 늦게 온 앞 응답이 뒤의 변경을 덮지 않게 합니다.
 */
export function useSaveNotificationSettings() {
  const qc = useQueryClient();
  const mutationKey = [...accountKeys.notifications, "save"];
  return useMutation({
    mutationKey,
    mutationFn: (settings: NotificationSettings) => http.put<NotificationSettings>("/me/notification-settings", settings),
    onMutate: async (settings) => {
      await qc.cancelQueries({ queryKey: accountKeys.notifications });
      const previous = qc.getQueryData<NotificationSettings>(accountKeys.notifications);
      qc.setQueryData(accountKeys.notifications, settings);
      return { previous };
    },
    onError: (_error, _settings, context) => {
      if (context?.previous) qc.setQueryData(accountKeys.notifications, context.previous);
      else void qc.resetQueries({ queryKey: accountKeys.notifications });
    },
    // onSuccess가 도는 동안 이 요청도 아직 진행 중으로 세므로, 1이면 마지막 요청입니다
    onSuccess: (s) => {
      if (qc.isMutating({ mutationKey }) <= 1) qc.setQueryData(accountKeys.notifications, s);
    },
  });
}

export const useDevices = () => useQuery({ queryKey: accountKeys.devices, queryFn: () => http.get<Device[]>("/me/devices") });

export function useUpdateDevice() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, pushEnabled }: { id: string; pushEnabled: boolean }) => http.patch<Device>(`/me/devices/${id}`, { pushEnabled }),
    onSuccess: () => qc.invalidateQueries({ queryKey: accountKeys.devices }),
  });
}

export function useRemoveDevice() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => http.delete<void>(`/me/devices/${id}`),
    onSuccess: () => qc.invalidateQueries({ queryKey: accountKeys.devices }),
  });
}

export const useWithdraw = () =>
  useMutation({ mutationFn: (input: { reason: string; detail: string }) => http.post<void>("/me/withdrawal", input) });
